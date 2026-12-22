# SNI Tunnel 2.2.9 - lower latency and snappier responses

Latency-focused tuning of the local relay and the generated core
configuration. No Xray core change.

- **TCP_NODELAY is always on for relay sockets.** Previously the default
  Balanced mode left Nagle enabled, so small interactive writes (keystrokes,
  game packets, DNS, HTTP requests) could wait up to 40 ms before being sent.
  The performance modes now only tune copy buffer sizes.
- **Server sockets disable Nagle and enable TCP Fast Open (Linux).** The
  generated config now sets `sockopt.tcpNoDelay` on the outbound, and
  `sockopt.tcpFastOpen` on Linux, saving a handshake round trip per new
  server connection when the server supports it (the kernel falls back
  automatically otherwise).
- Carries the 2.2.8 Linux helper connect fix and Android 1.1.8 APKs.

Validated: full library suite (152 tests) passes, clippy is clean for the
changed files, and the bundled Xray core accepts the generated config
(`xray run -test`: Configuration OK). See TEST_RESULTS.md and SHA256SUMS.
