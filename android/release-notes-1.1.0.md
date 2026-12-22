# SNI Tunnel for Android 1.1.0

Phone update. The Xray core binary, the desktop app and their stores are unchanged.

## New phone interface
- Bottom navigation: Connection, Configs, Usage, Settings.
- Searchable Settings with grouped cards, device ID with offline QR and copy.
- System / Light / Dark appearance and seven palettes (SNI, Aurora, Ember,
  Graphite, Orchid, Paper, Matcha).
- 30-day measured usage totals and a daily bar chart, with a Connection-tab
  usage card toggle.

## New features, all wired to real behavior
- Connection: VPN or proxy-only; automatic server selection (off / all servers /
  favorites, picked by measured TCP latency); connect on a matching SNI Tunnel
  hotspot; Quick Settings tile; live speed in the notification.
- Anti-censorship: TLS Fragment (`finalmask.tcp` fragmentation, verified against
  Xray 26.10.21) and Global SNI Override applied to SNI and WebSocket Host.
- Advanced: ad/tracker domain blocking via routing + blackhole with inbound
  sniffing; QUIC block (UDP/443); gaming mode (MTU 1280, TCP Fast Open, mux off);
  double VPN via VMess → VMess `dialerProxy`; smart battery saver that pauses the
  VPN on screen-off and reconnects on screen-on.
- DNS: DoH, DoQ, UDP and a TCP:853 fallback selected for the pinned core;
  remote server presets and an independent bootstrap DNS.
- Routing: per-app include/exclude lists via Android's VpnService, IPv6,
  bypass private networks, and an upstream-DNS mode that stops overriding DNS.
- Hotspot sharing: local HTTP+SOCKS5 `mixed` inbound on a configurable port,
  optional username/password, and a real detected device address. Root and
  Shizuku methods are shown only as unavailable when the device cannot support
  transparent forwarding; no fake toggle is presented.

## Validation
`testPhoneDebugUnitTest`, `testTvDebugUnitTest` and debug assembly pass.
`AdvancedConfigTest` validates generated configs against the pinned Xray
26.10.21 binary with `xray run -test` for every DNS mode when `XRAY_TEST_BINARY`
is provided. No physical device test was performed in this build environment.
