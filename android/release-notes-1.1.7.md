# SNI Tunnel for Android 1.1.7

IPv6 hang fix.

## Fixed
- **Apps could hang with IPv6 off.** DNS still returned AAAA (IPv6) answers
  while IPv6 was routed into a blackhole, so apps (thumbnails, Play Store
  installs) waited on dead IPv6 connections. While the IPv6 option is off, AAAA
  queries now get an empty answer, so apps use IPv4 immediately.
- IPv6 remains fully captured by the VPN (tunneled when enabled, blocked when
  disabled), so it cannot bypass the tunnel.

## Validation
54 JVM tests per flavor pass, including the new AAAA-suppression assertion and
Xray `run -test` validation of every DNS mode. No physical device was
available. versionCode 15. No Xray core change.
