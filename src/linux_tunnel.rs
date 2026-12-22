//! Native Slint front end over the existing, separately elevated Linux helper.
use crate::{
    compat,
    engine::{Phase, StatsEvent},
    logging::Logger,
    migration,
    model::{Endpoint, Settings},
    util,
    xray::{self, CoreCaps},
};
use anyhow::{Context, Result};
use serde_json::Value;
use std::{path::PathBuf, process::Stdio, time::Instant};
use tokio::{
    io::{AsyncBufReadExt, AsyncWriteExt, BufReader},
    process::{Child, ChildStdin},
    sync::mpsc,
};

pub struct LinuxTunnel {
    child: Child,
    stdin: Option<ChildStdin>,
    config: PathBuf,
    pub lines: mpsc::Receiver<String>,
    reader: tokio::task::JoinHandle<()>,
    started: Option<Instant>,
    previous: Option<(u64, u64, Instant)>,
    up: u64,
    down: u64,
}
/// The Xray core the privileged helper runs, next to the executable.
fn core_path() -> Result<PathBuf> {
    let exe = std::env::current_exe()?;
    let core = exe.parent().unwrap().join("core/xray");
    anyhow::ensure!(
        core.is_file(),
        "Linux TUN core is missing; install the complete V2 package"
    );
    Ok(core)
}

/// The Xray document the privileged Linux helper runs.
///
/// The Linux package ships the native 1.6.1 core, so the legacy VMess +
/// WebSocket + TLS document is kept for profiles that were already working
/// without a certificate pin. A repaired profile carries a pin, which that
/// document cannot express, so it uses the modern outbound builder: it emits
/// `allowInsecure` for the 1.6.1 core and `pinnedPeerCertSha256` for Xray 26.
/// The private SOCKS inbound always accepts UDP because the helper proves a
/// SOCKS5 UDP association before it installs any route.
pub fn tun_config(ep: &Endpoint, settings: &Settings, port: u16, logger: &Logger) -> Result<Value> {
    let caps = xray::ensure_core_caps(&core_path()?, logger);
    tun_config_with_caps(ep, settings, port, caps, logger)
}

fn tun_config_with_caps(
    ep: &Endpoint,
    settings: &Settings,
    port: u16,
    caps: CoreCaps,
    logger: &Logger,
) -> Result<Value> {
    if ep.protocol == "vmess"
        && ep.network == "ws"
        && ep.tls
        && ep.pinned_cert_sha256.trim().is_empty()
    {
        return compat::config(ep, port, "", "warning");
    }
    if !ep.pinned_cert_sha256.trim().is_empty() && caps.allow_insecure {
        logger.warn(
            "Linux TUN: the bundled Xray 1.6.1 core cannot pin certificates; the server certificate is accepted without verification",
        );
    }
    Ok(xray::build_config_udp_with_caps(
        ep, settings, port, true, caps,
    ))
}

impl LinuxTunnel {
    pub async fn start(
        ep: &Endpoint,
        settings: &crate::model::Settings,
        logger: &Logger,
    ) -> Result<Self> {
        let helper = std::env::current_exe()?
            .parent()
            .unwrap()
            .join("network.py");
        anyhow::ensure!(
            helper.is_file(),
            "Linux TUN helper is missing; install the complete V2 package"
        );
        let config = util::app_dir().join(format!("linux-tun-{}.json", uuid::Uuid::new_v4()));
        let value = tun_config(ep, settings, util::free_port(), logger)?;
        migration::private_write(&config, &serde_json::to_vec(&value)?)?;
        let mut command = tokio::process::Command::new("pkexec");
        command
            .arg("/usr/bin/python3")
            .arg(&helper)
            .arg("--config")
            .arg(&config);
        command
            .arg("--health-settings")
            .arg(serde_json::to_string(&settings.health)?);
        if settings.kill_switch {
            command.arg("--kill-switch");
        }
        if !settings.auto_reconnect {
            command.arg("--no-recovery");
        }
        let spawned = command
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .kill_on_drop(true)
            .spawn();
        let mut child = match spawned {
            Ok(c) => c,
            Err(e) => {
                let _ = std::fs::remove_file(&config);
                return Err(e).context("Start Linux permission helper");
            }
        };
        let stdin = child.stdin.take();
        let stdout = child.stdout.take().unwrap();
        let stderr = child.stderr.take().unwrap();
        let (tx, lines) = mpsc::channel(256);
        let tx_error = tx.clone();
        let error_logger = logger.clone();
        tokio::spawn(async move {
            let mut input = BufReader::new(stderr).lines();
            while let Ok(Some(line)) = input.next_line().await {
                error_logger.warn(line.clone());
                if tx_error.send(format!("HELPER: {line}")).await.is_err() {
                    break;
                }
            }
        });
        let reader = tokio::spawn(async move {
            let mut input = BufReader::new(stdout).lines();
            while let Ok(Some(line)) = input.next_line().await {
                if tx.send(line).await.is_err() {
                    break;
                }
            }
        });
        Ok(Self {
            child,
            stdin,
            config,
            lines,
            reader,
            started: None,
            previous: None,
            up: 0,
            down: 0,
        })
    }
    pub async fn verify(&mut self) -> Result<()> {
        let input = self.stdin.as_mut().context("Helper input is closed")?;
        input.write_all(b"verify\n").await?;
        input.flush().await?;
        Ok(())
    }
    pub fn phase(line: &str) -> Option<Phase> {
        if line.starts_with("CONNECTED:") || line.starts_with("VERIFIED:") {
            Some(Phase::FullForwarding)
        } else if line.starts_with("RECONNECTING:") {
            Some(Phase::Reconnecting)
        } else if line.starts_with("DEGRADED:") {
            Some(Phase::Degraded)
        } else if line.starts_with("CONFIGURING:") {
            Some(Phase::Configuring)
        } else if line.starts_with("VERIFYING:") {
            Some(Phase::Verifying)
        } else if line.starts_with("ERROR:") {
            Some(Phase::Error)
        } else {
            None
        }
    }
    pub fn stats(&mut self) -> StatsEvent {
        let read = |name| {
            std::fs::read_to_string(format!("/sys/class/net/sni0/statistics/{name}_bytes"))
                .ok()
                .and_then(|s| s.trim().parse::<u64>().ok())
        };
        let mut up_speed = 0;
        let mut down_speed = 0;
        if let (Some(tx), Some(rx)) = (read("tx"), read("rx")) {
            let now = Instant::now();
            if let Some((old_tx, old_rx, then)) = self.previous {
                let elapsed = now.duration_since(then).as_secs_f64().max(0.001);
                let up = tx.saturating_sub(old_tx);
                let down = rx.saturating_sub(old_rx);
                self.up += up;
                self.down += down;
                up_speed = (up as f64 / elapsed) as u64;
                down_speed = (down as f64 / elapsed) as u64;
            }
            self.previous = Some((tx, rx, now));
        } else {
            self.previous = None;
        }
        StatsEvent {
            up: self.up,
            down: self.down,
            up_speed,
            down_speed,
            uptime_secs: self.started.map(|s| s.elapsed().as_secs()).unwrap_or(0),
            ..Default::default()
        }
    }
    pub fn mark_connected(&mut self) {
        if self.started.is_none() {
            self.started = Some(Instant::now());
        }
    }
    pub fn exit_code(&mut self) -> Option<i32> {
        self.child
            .try_wait()
            .ok()
            .flatten()
            .map(|s| s.code().unwrap_or(-1))
    }
    pub async fn stop(mut self) -> Result<()> {
        if let Some(mut input) = self.stdin.take() {
            let _ = input.write_all(b"stop\n").await;
            let _ = input.flush().await;
        }
        // The helper checks for "stop" between steps; a short grace period keeps
        // Disconnect responsive even while it is mid-verification.
        let clean = matches!(tokio::time::timeout(std::time::Duration::from_secs(8), self.child.wait()).await,
            Ok(Ok(status)) if status.success());
        if !clean {
            let _ = self.child.kill().await;
        }
        self.reader.abort();
        let _ = std::fs::remove_file(&self.config);
        anyhow::ensure!(
            clean,
            "Privileged helper stopped unexpectedly; protection cleanup needs recovery"
        );
        Ok(())
    }
    pub async fn recover() -> Result<()> {
        let helper = std::env::current_exe()?
            .parent()
            .unwrap()
            .join("network.py");
        let mut command = tokio::process::Command::new("pkexec");
        command
            .args(["/usr/bin/python3"])
            .arg(helper)
            .arg("--recover")
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .kill_on_drop(true);
        // Bounded so Disconnect cannot wait on an unanswered authorization
        // prompt forever; the journal still allows a later manual recovery.
        let result =
            tokio::time::timeout(std::time::Duration::from_secs(20), command.status()).await??;
        anyhow::ensure!(result.success(), "Emergency recovery failed or authorization was cancelled; run the installed network.py --recover with administrator rights");
        Ok(())
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn only_verified_lines_report_success() {
        assert_eq!(
            LinuxTunnel::phase("DEGRADED: probe failed"),
            Some(Phase::Degraded)
        );
        assert_eq!(
            LinuxTunnel::phase("VERIFYING: starting"),
            Some(Phase::Verifying)
        );
        assert_eq!(
            LinuxTunnel::phase("CONNECTED: HTTPS and UDP verified"),
            Some(Phase::FullForwarding)
        );
        assert_eq!(LinuxTunnel::phase("Xray process started"), None);
    }

    fn ep_ws() -> Endpoint {
        Endpoint {
            protocol: "vmess".into(),
            network: "ws".into(),
            tls: true,
            sni: "ea.com".into(),
            ws_host: "ea.com".into(),
            ws_path: "/ws".into(),
            address: "51.195.91.135".into(),
            port: 10001,
            uuid: "b831381d-6324-4d53-ad4f-8cda48b30811".into(),
            allow_insecure: true,
            ..Default::default()
        }
    }

    fn legacy() -> CoreCaps {
        CoreCaps {
            xudp: false,
            allow_insecure: true,
        }
    }

    fn modern() -> CoreCaps {
        CoreCaps {
            xudp: true,
            allow_insecure: false,
        }
    }

    #[test]
    fn unpinned_legacy_profile_keeps_the_compatibility_document() {
        let ep = ep_ws();
        let logger = Logger::new();
        let value =
            tun_config_with_caps(&ep, &Settings::default(), 1080, legacy(), &logger).unwrap();
        let expected = compat::config(&ep, 1080, "", "warning").unwrap();
        assert_eq!(value, expected);
        assert_eq!(value["inbounds"][0]["settings"]["udp"], true);
    }

    #[test]
    fn pinned_profile_uses_the_modern_builder_on_a_legacy_core() {
        let mut ep = ep_ws();
        ep.pinned_cert_sha256 = "ab".repeat(32);
        let logger = Logger::new();
        let value =
            tun_config_with_caps(&ep, &Settings::default(), 1080, legacy(), &logger).unwrap();
        let tls = &value["outbounds"][0]["streamSettings"]["tlsSettings"];
        assert_eq!(tls["allowInsecure"], true);
        assert!(tls.get("pinnedPeerCertSha256").is_none());
        assert_eq!(value["inbounds"][0]["settings"]["udp"], true);
    }

    #[test]
    fn pinned_profile_uses_the_modern_builder_on_a_modern_core() {
        let mut ep = ep_ws();
        ep.pinned_cert_sha256 = "ab".repeat(32);
        let logger = Logger::new();
        let value =
            tun_config_with_caps(&ep, &Settings::default(), 1080, modern(), &logger).unwrap();
        let tls = &value["outbounds"][0]["streamSettings"]["tlsSettings"];
        assert_eq!(tls["pinnedPeerCertSha256"], "ab".repeat(32));
        assert!(tls.get("allowInsecure").is_none());
    }

    #[test]
    fn every_tun_document_keeps_the_socks_inbound_on_the_requested_port() {
        let logger = Logger::new();
        for caps in [legacy(), modern()] {
            for pin in ["", &"ab".repeat(32)] {
                let mut ep = ep_ws();
                ep.pinned_cert_sha256 = pin.into();
                let value =
                    tun_config_with_caps(&ep, &Settings::default(), 4321, caps, &logger).unwrap();
                assert_eq!(value["inbounds"][0]["protocol"], "socks");
                assert_eq!(value["inbounds"][0]["port"], 4321);
                assert_eq!(value["inbounds"][0]["settings"]["udp"], true);
                assert_eq!(
                    value["outbounds"][0]["settings"]["vnext"][0]["address"],
                    "51.195.91.135"
                );
            }
        }
    }
}
