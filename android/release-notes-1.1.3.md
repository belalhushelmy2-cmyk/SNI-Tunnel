# SNI Tunnel for Android 1.1.3

Connection fixes verified against a live server with the real Xray core.

## Fixed
- **WebSocket + TLS could never connect when the profile offered `h2` in
  ALPN.** The server negotiated HTTP/2 and the WebSocket upgrade failed with
  "protocol h2 is not supported". WebSocket profiles now offer only
  `http/1.1`.
- **Certificate name mismatch.** When the server certificate does not cover
  the profile's SNI (for example SNI `ea.com` on a host whose certificate is
  for its own domain), the app now retries automatically with the dial host as
  the certificate verification name. The SNI itself is not changed.
- **Automatic TLS repair ladder.** After the name repair, a still-failing TLS
  probe retries with ClientHello fragmentation and then TLS 1.2. Repairs apply
  to that session only and are never saved into the profile; every step is
  logged in Activity.
- Unknown VMess `scy` values (providers often send `tls`) are normalized to
  `auto` when building the core config instead of rejecting the link; the
  stored profile is unchanged.

## Validation
- The exact generated config for the reported profile was run with the pinned
  Xray 26.10.21 against the real server: SOCKS and the HTTP mixed inbound both
  returned the server's public IP, the app's HTTPS probe took 830 ms and the
  tunneled DNS probe passed.
- 46 JVM tests per flavor cover the ALPN filter, `scy` normalization and the
  bounded repair ladder. No physical device was available; device VPN setup
  remains covered by tests and code paths.
- versionCode 11. No Xray core change.
