# SNI Tunnel for Android 1.1.11

Fixes app-level DNS bypass and QUIC stalls.

## Fixed
- **Apps no longer bypass the VPN's DNS.** Android Private DNS and some apps
  send DNS-over-TLS directly on port 853, which got AAAA (IPv6) answers from
  outside the tunnel even with IPv6 disabled. Those apps then hammered IPv6
  addresses that the tunnel had to block. Port 853 is now blocked, so apps
  fall back to the tunnel's DNS, which respects the IPv6 setting.
- **Block QUIC is on by default.** Your server does not relay UDP 443, so apps
  using QUIC (YouTube, Chrome, Play Store) retransmitted indefinitely instead
  of falling back to TCP. With QUIC blocked by default, they go straight to
  TCP, which works at full speed.

## What this means with IPv6 OFF
All app DNS resolves through the tunnel to IPv4 addresses only, and all
connections use TCP over the proxy — the same path verified on the desktop.

## Validation (before release)
- Generated config validated with `xray run -test`: Configuration OK
- Real-server checks: DNS A answers returned, AAAA empty; port 853 and
  UDP 443 confirmed `[block]`; YouTube thumbnail HTTP 200; 10 MB download
  HTTP 200.
- All Android phone/TV unit tests pass.
