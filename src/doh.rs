//! DNS-over-HTTPS fallback.
//!
//! A censor (or a router with a blocklist) often answers `NXDOMAIN` for the
//! host of a working server. Resolving the name over HTTPS to a public
//! resolver gets the real address without touching the local resolver, so an
//! imported link keeps working exactly as it was written.

use anyhow::{Context, Result};
use serde_json::Value;
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};
use std::time::Duration;

/// Public resolvers that speak the JSON API (`application/dns-json`).
/// IP-literal URLs only: resolving a DoH hostname first can hang exactly when
/// DNS is the thing being repaired.
const ENDPOINTS: &[&str] = &[
    "https://1.1.1.1/dns-query",
    "https://8.8.8.8/resolve",
];

/// Pull the A/AAAA answers out of a DNS-JSON document.
pub fn parse_answer(body: &str) -> Vec<IpAddr> {
    let value: Value = match serde_json::from_str(body) {
        Ok(v) => v,
        Err(_) => return Vec::new(),
    };
    let mut out = Vec::new();
    if let Some(answers) = value.get("Answer").and_then(Value::as_array) {
        for answer in answers {
            let kind = answer.get("type").and_then(Value::as_u64).unwrap_or(0);
            let data = match answer.get("data").and_then(Value::as_str) {
                Some(d) => d.trim(),
                None => continue,
            };
            match kind {
                1 => {
                    if let Ok(v4) = data.parse::<Ipv4Addr>() {
                        out.push(IpAddr::V4(v4));
                    }
                }
                28 => {
                    if let Ok(v6) = data.parse::<Ipv6Addr>() {
                        out.push(IpAddr::V6(v6));
                    }
                }
                _ => {}
            }
        }
    }
    out
}

fn encode(host: &str) -> String {
    // Hostnames are almost always plain ASCII; percent-encode anything that is
    // not unreserved so a Unicode name still produces a valid query.
    let mut out = String::with_capacity(host.len());
    for b in host.as_bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'.' | b'_' | b'~' => {
                out.push(*b as char)
            }
            _ => out.push_str(&format!("%{b:02X}")),
        }
    }
    out
}

/// IPv4 first, then IPv6, no duplicates.
pub fn order(mut ips: Vec<IpAddr>) -> Vec<IpAddr> {
    let mut seen = Vec::new();
    ips.retain(|ip| {
        if seen.contains(ip) {
            false
        } else {
            seen.push(*ip);
            true
        }
    });
    ips.sort_by_key(|ip| ip.is_ipv6());
    ips
}

/// Resolve `host` through DNS-over-HTTPS.
///
/// Every resolver is asked for A and AAAA records until one of them answers,
/// so a single blocked resolver does not break the fallback.
pub async fn resolve(host: &str) -> Result<Vec<IpAddr>> {
    let host = host.trim();
    anyhow::ensure!(!host.is_empty(), "no host to resolve");
    if let Ok(ip) = host.parse::<IpAddr>() {
        return Ok(vec![ip]);
    }
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(6))
        .user_agent("SniTunnel")
        .build()
        .context("build the DoH client")?;
    let name = encode(host);
    let mut last_error = String::new();
    for base in ENDPOINTS {
        let mut found = Vec::new();
        for kind in ["A", "AAAA"] {
            let url = format!("{base}?name={name}&type={kind}");
            let request = client
                .get(&url)
                .header("accept", "application/dns-json")
                .send()
                .await;
            match request {
                Ok(response) => match response.text().await {
                    Ok(text) => found.extend(parse_answer(&text)),
                    Err(e) => last_error = e.to_string(),
                },
                Err(e) => last_error = e.to_string(),
            }
            if !found.is_empty() && kind == "A" {
                // Most censored networks only break name resolution; an IPv4
                // answer is enough and avoids a slow AAAA query.
                break;
            }
        }
        let ordered = order(found);
        if !ordered.is_empty() {
            return Ok(ordered);
        }
    }
    anyhow::bail!(
        "DNS-over-HTTPS could not resolve {host}{}",
        if last_error.is_empty() {
            String::new()
        } else {
            format!(" ({last_error})")
        }
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_a_and_aaaa_answers() {
        let body = r#"{"Status":0,"Answer":[
            {"name":"gr1.example.com","type":1,"TTL":60,"data":"51.195.91.135"},
            {"name":"gr1.example.com","type":28,"TTL":60,"data":"2001:db8::1"},
            {"name":"gr1.example.com","type":5,"TTL":60,"data":"alias.example.com"}]}"#;
        let ips = parse_answer(body);
        assert_eq!(ips.len(), 2);
        assert_eq!(ips[0].to_string(), "51.195.91.135");
        assert!(ips[1].is_ipv6());
    }

    #[test]
    fn ignores_errors_and_garbage() {
        assert!(parse_answer(r#"{"Status":3}"#).is_empty());
        assert!(parse_answer("not json").is_empty());
        assert!(parse_answer(r#"{"Answer":[{"type":1,"data":"999.1.1.1"}]}"#).is_empty());
    }

    #[test]
    fn order_prefers_ipv4_and_deduplicates() {
        let a: IpAddr = "2001:db8::1".parse().unwrap();
        let b: IpAddr = "1.2.3.4".parse().unwrap();
        let ordered = order(vec![a, b, b]);
        assert_eq!(ordered, vec![b, a]);
    }

    #[test]
    fn literal_addresses_short_circuit() {
        let runtime = tokio::runtime::Builder::new_current_thread()
            .enable_all()
            .build()
            .unwrap();
        let ips = runtime.block_on(resolve("192.0.2.7")).unwrap();
        assert_eq!(ips[0].to_string(), "192.0.2.7");
    }
}
