# SNI Tunnel 2.2.2 — Linux TUN certificate pins

Linux TUN mode no longer refuses to start when the link-repair pass pins the
server certificate. The GUI error **"Linux TUN: NetMod 1.6.1 cannot preserve
an explicit certificate pin; disable compatibility to use this profile"** is
fixed.

- The privileged Linux helper used the legacy VMess-only NetMod compatibility
  document for every profile. That document rejects an explicit certificate
  pin, so a link whose SNI is not covered by the server certificate (the
  repair pass pins the presented certificate) aborted before the helper ran.
- Pinned profiles now use the modern outbound builder. The bundled Xray 1.6.1
  core receives `allowInsecure` and the app logs that the certificate is
  accepted without verification; an Xray 26 core receives
  `pinnedPeerCertSha256` and keeps verification on.
- The private SOCKS inbound stays UDP-capable in every TUN document. The
  helper proves a SOCKS5 UDP association before it installs any route.
- Unpinned VMess + WebSocket + TLS profiles keep the exact legacy document
  they used before, so existing working profiles are unchanged.

No core binary or core version was changed in this release. Windows, macOS,
FreeBSD, the Android phone/TV 1.0.6 APKs, routing, DNS settings and user
profiles are unchanged.

Linux downloads include the portable archive and source zip; Windows,
Android, DEB/RPM/Arch and offline packages are published with the same asset
names as 2.2.1. User configuration is preserved.

See TEST_RESULTS.md for validation and SHA256SUMS for download integrity.