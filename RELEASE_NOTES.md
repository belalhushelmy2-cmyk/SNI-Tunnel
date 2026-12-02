# SNI Tunnel 2.2.1 — TUN mode DNS repair

The GUI failure in TUN mode is fixed: **"Server DNS unavailable: [Errno -2] Name or service not known"** no longer happens before the tunnel starts.

- The link-repair pass now runs **before** Linux TUN setup and before the
  Windows `connect_tun` path. The Linux TUN path resolves the server in order
  to exempt it from the routing table, and that lookup previously happened
  before DNS-over-HTTPS repair, so a locally blocked name aborted the whole
  connection.
- Recovery (`auto-reconnect`) reuses the repaired endpoint, so a retry no
  longer repeats the original failed lookup.
- VMess, VLESS and VLESS REALITY links can still be used exactly as received:
  blocked names are resolved over DNS-over-HTTPS, a certificate that does not
  cover the SNI is pinned for the session, and flaky endpoints are
  multiplexed. SNI and WebSocket Host always stay as the link says.

VLESS REALITY needs a modern Xray core (the desktop app downloads 26.3.27).
The native 1.6.1 core shipped in the Linux package supports ordinary VLESS
over TCP/WebSocket/TLS but not REALITY. No core binary or core version was
changed in this release.

Desktop Xray, routing, DNS settings, profiles and the Android phone/TV 1.0.6
APKs are unchanged. macOS and FreeBSD previews remain available in the
[previous release](https://github.com/belalhushelmy2-cmyk/SNI-Tunnel/releases/tag/v2.1.5).

Linux downloads include the portable archive and source zip; Windows,
Android, DEB/RPM/Arch and offline packages are published with the same asset
names as 2.2.0. User configuration is preserved.

See TEST_RESULTS.md for validation and SHA256SUMS for download integrity.
