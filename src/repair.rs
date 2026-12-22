//! Repair an imported link instead of asking the user to edit it.
//!
//! Share links are written for a *different* network than the one they are
//! used on. The three failures that make a correct link look broken are:
//!
//! 1. the local resolver lies about the server name (`NXDOMAIN` for a host
//!    that exists), so the tunnel never dials anything;
//! 2. the certificate does not cover the SNI the link carries (the whole
//!    point of the SNI trick), so TLS verification aborts;
//! 3. the endpoint drops a share of its handshakes, so every new connection
//!    is a coin flip unless it is multiplexed.
//!
//! [`prepare`] resolves, pins and multiplexes as needed and reports exactly
//! what it changed. Nothing is written to the stored profile: the repairs
//! live for the session that needed them.

use crate::logging::Logger;
use crate::model::Endpoint;
use anyhow::{Context, Result};
use std::time::Duration;

/// What [`prepare`] changed for this connection.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Repair {
    /// `system`, `doh` or `literal` (the address already was an IP).
    pub resolved_via: String,
    /// The address the tunnel will dial (a resolved IP when DNS was blocked).
    pub dial_address: String,
    /// A certificate was pinned because it does not cover the SNI.
    pub pinned: bool,
    /// MUX was switched on because the endpoint drops handshakes.
    pub mux: bool,
    /// Human-readable explanation of every change.
    pub notes: Vec<String>,
}

impl Repair {
    pub fn changed(&self) -> bool {
        self.pinned || self.mux || self.resolved_via == "doh"
    }

    pub fn summary(&self) -> String {
        if self.notes.is_empty() {
            "the link was used exactly as written".into()
        } else {
            self.notes.join("; ")
        }
    }
}

/// Does this error mean "the certificate is not acceptable"?
///
/// rustls says `invalid peer certificate: ...`, native-tls mentions the
/// certificate or the hostname. A dropped handshake (EOF/timeout) is *not*
/// a certificate problem and must not be pinned over.
pub fn looks_like_cert_error(text: &str) -> bool {
    let t = text.to_ascii_lowercase();
    t.contains("certificate")
        || t.contains("unknownissuer")
        || t.contains("not valid for name")
        || t.contains("hostname mismatch")
        || t.contains("handshake failure")
        || t.contains("bad certificate")
}

/// Fetch the leaf certificate the server presents, without verifying it, and
/// return its SHA-256 (hex).
///
/// This is trust-on-first-use for the session: the tunnel pins exactly the
/// certificate that was just fetched, so a later swap is still rejected.
pub async fn presented_cert_sha256(host: &str, port: u16, sni: &str) -> Result<String> {
    use sha2::{Digest, Sha256};
    let der = presented_cert(host, port, sni).await?;
    Ok(hex::encode(Sha256::digest(&der)))
}

#[cfg(not(windows))]
async fn presented_cert(host: &str, port: u16, sni: &str) -> Result<Vec<u8>> {
    use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
    use rustls::pki_types::{CertificateDer, ServerName, UnixTime};
    use rustls::{ClientConfig, DigitallySignedStruct, Error, SignatureScheme};
    use std::sync::Arc;

    #[derive(Debug)]
    struct NoVerify(Arc<rustls::crypto::CryptoProvider>);

    impl ServerCertVerifier for NoVerify {
        fn verify_server_cert(
            &self,
            _end_entity: &CertificateDer<'_>,
            _intermediates: &[CertificateDer<'_>],
            _server_name: &ServerName<'_>,
            _ocsp: &[u8],
            _now: UnixTime,
        ) -> Result<ServerCertVerified, Error> {
            Ok(ServerCertVerified::assertion())
        }

        fn verify_tls12_signature(
            &self,
            message: &[u8],
            cert: &CertificateDer<'_>,
            dss: &DigitallySignedStruct,
        ) -> Result<HandshakeSignatureValid, Error> {
            rustls::crypto::verify_tls12_signature(
                message,
                cert,
                dss,
                &self.0.signature_verification_algorithms,
            )
        }

        fn verify_tls13_signature(
            &self,
            message: &[u8],
            cert: &CertificateDer<'_>,
            dss: &DigitallySignedStruct,
        ) -> Result<HandshakeSignatureValid, Error> {
            rustls::crypto::verify_tls13_signature(
                message,
                cert,
                dss,
                &self.0.signature_verification_algorithms,
            )
        }

        fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
            self.0.signature_verification_algorithms.supported_schemes()
        }
    }

    let provider = rustls::crypto::ring::default_provider();
    let config = ClientConfig::builder_with_provider(Arc::new(provider.clone()))
        .with_safe_default_protocol_versions()
        .context("build the TLS policy")?
        .dangerous()
        .with_custom_certificate_verifier(Arc::new(NoVerify(Arc::new(provider))))
        .with_no_client_auth();
    let connector = tokio_rustls::TlsConnector::from(Arc::new(config));

    let name = if sni.trim().is_empty() { host } else { sni };
    let stream = tokio::time::timeout(
        Duration::from_secs(4),
        crate::dial::connect(host, port, Duration::from_secs(4)),
    )
    .await
    .context("TLS: TCP connect timed out")?
    .context("TLS: TCP connect failed")?;
    let server_name = ServerName::try_from(name.to_string())
        .map_err(|_| anyhow::anyhow!("'{name}' is not a valid server name"))?;
    let tls = tokio::time::timeout(
        Duration::from_secs(4),
        connector.connect(server_name, stream),
    )
    .await
    .context("TLS handshake timed out")?
    .context("TLS handshake failed")?;
    let der = tls
        .get_ref()
        .1
        .peer_certificates()
        .and_then(|c| c.first())
        .map(|c| c.as_ref().to_vec())
        .context("the server did not present a certificate")?;
    Ok(der)
}

#[cfg(windows)]
async fn presented_cert(host: &str, port: u16, sni: &str) -> Result<Vec<u8>> {
    let name = if sni.trim().is_empty() { host } else { sni };
    let stream = tokio::time::timeout(
        Duration::from_secs(4),
        crate::dial::connect(host, port, Duration::from_secs(4)),
    )
    .await
    .context("TLS: TCP connect timed out")?
    .context("TLS: TCP connect failed")?;
    let connector = native_tls::TlsConnector::builder()
        .danger_accept_invalid_certs(true)
        .danger_accept_invalid_hostnames(true)
        .build()
        .context("build TLS connector")?;
    let connector = tokio_native_tls::TlsConnector::from(connector);
    let tls = tokio::time::timeout(Duration::from_secs(4), connector.connect(name, stream))
        .await
        .context("TLS handshake timed out")?
        .context("TLS handshake failed")?;
    tls.get_ref()
        .peer_certificate()
        .context("read the server certificate")?
        .context("the server did not present a certificate")?
        .to_der()
        .context("encode the server certificate")
}

/// Prepare an endpoint that was imported exactly as it was written.
///
/// Returns the list of repairs; the endpoint is updated in place.
pub async fn prepare(ep: &mut Endpoint, logger: &Logger, enabled: bool) -> Result<Repair> {
    let mut repair = Repair {
        dial_address: ep.address.clone(),
        ..Repair::default()
    };
    if !enabled {
        return Ok(repair);
    }

    // 1. The name has to resolve somewhere before anything else can work.
    if ep.address.parse::<std::net::IpAddr>().is_err() {
        match crate::netcheck::resolve(&ep.address, ep.port).await {
            Ok(_) => repair.resolved_via = "system".into(),
            Err(system_error) => {
                let addresses = crate::doh::resolve(&ep.address).await.with_context(|| {
                    format!("{system_error:#}; DNS-over-HTTPS could not resolve it either")
                })?;
                let ip = addresses[0];
                let note = format!(
                    "the local resolver cannot resolve {} ({system_error:#}); dialing {ip} from DNS-over-HTTPS",
                    ep.address
                );
                logger.warn(note.clone());
                ep.address = ip.to_string();
                repair.dial_address = ep.address.clone();
                repair.resolved_via = "doh".into();
                repair.notes.push(note);
            }
        }
    } else {
        repair.resolved_via = "literal".into();
    }

    // 2. Does the certificate cover the SNI the link carries?
    if ep.tls && ep.pinned_cert_sha256.trim().is_empty() {
        // Probe in parallel instead of sequentially: 3 probes at 4 s each
        // used to take up to 12 s; now they finish in ~4 s.
        let mut handles = Vec::with_capacity(2);
        for _ in 0..2 {
            let dial = repair.dial_address.clone();
            let sni = ep.sni.clone();
            let allow = ep.allow_insecure;
            let port = ep.port;
            handles.push(tokio::spawn(async move {
                crate::netcheck::tls_probe(&dial, port, &sni, allow, Duration::from_secs(4)).await
            }));
        }
        let mut failures = Vec::new();
        let mut accepted = 0;
        for h in handles {
            match h.await {
                Ok(Ok(_)) => accepted += 1,
                Ok(Err(e)) => failures.push(format!("{e:#}")),
                Err(e) => failures.push(format!("probe panicked: {e}")),
            }
        }

        if failures.iter().any(|f| looks_like_cert_error(f)) {
            match presented_cert_sha256(&repair.dial_address, ep.port, &ep.sni).await {
                Ok(hash) => {
                    let note = format!(
                        "SNI '{}' is not covered by the server certificate; pinning the certificate the server presents ({}) for this session",
                        ep.sni,
                        &hash[..hash.len().min(16)]
                    );
                    logger.warn(note.clone());
                    ep.pinned_cert_sha256 = hash;
                    repair.pinned = true;
                    repair.notes.push(note);
                }
                Err(e) => logger.warn(format!(
                    "the certificate does not cover SNI '{}' and could not be pinned: {e:#}",
                    ep.sni
                )),
            }
        } else if accepted > 0 && accepted < 2 && !ep.mux_enabled {
            // The endpoint stays up but drops some handshakes. One multiplexed
            // connection removes the coin flip from every new request.
            ep.mux_enabled = true;
            repair.mux = true;
            let note = format!(
                "the endpoint accepted {accepted} of 2 TLS handshakes; MUX is switched on so new requests reuse one connection"
            );
            logger.info(note.clone());
            repair.notes.push(note);
        }
    }

    if !repair.notes.is_empty() {
        logger.info(format!("link repair: {}", repair.summary()));
    }
    Ok(repair)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn certificate_problems_are_recognised() {
        assert!(looks_like_cert_error(
            "TLS handshake failed for SNI 'ea.com': invalid peer certificate: certificate not valid for name gr1.example.com"
        ));
        assert!(looks_like_cert_error(
            "TLS handshake failed: invalid peer certificate: UnknownIssuer"
        ));
        assert!(looks_like_cert_error("certificate has expired"));
    }

    #[test]
    fn transport_failures_are_not_mistaken_for_certificates() {
        assert!(!looks_like_cert_error(
            "TLS handshake failed: unexpected eof"
        ));
        assert!(!looks_like_cert_error(
            "TLS: TCP connect failed: connection refused"
        ));
        assert!(!looks_like_cert_error("TLS handshake timed out"));
    }

    #[test]
    fn an_untouched_repair_reports_no_change() {
        let r = Repair {
            resolved_via: "system".into(),
            ..Repair::default()
        };
        assert!(!r.changed());
        assert_eq!(r.summary(), "the link was used exactly as written");
    }

    #[test]
    fn a_doh_repair_counts_as_a_change() {
        let r = Repair {
            resolved_via: "doh".into(),
            ..Repair::default()
        };
        assert!(r.changed());
    }

    #[tokio::test]
    async fn a_disabled_repair_touches_nothing() {
        let logger = Logger::new();
        let mut ep = Endpoint {
            address: "no-such-host.invalid".into(),
            port: 443,
            ..Default::default()
        };
        let before = ep.clone();
        let repair = prepare(&mut ep, &logger, false).await.unwrap();
        assert_eq!(ep, before);
        assert!(!repair.changed());
    }
}
