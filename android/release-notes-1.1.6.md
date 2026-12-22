# SNI Tunnel for Android 1.1.6

Routing correctness and proof.

## Fixed
- **IPv6 could bypass the tunnel.** When the IPv6 option was off, the VPN did
  not claim IPv6 routes, so Android could send IPv6 traffic outside the tunnel
  on IPv6-capable carriers. IPv6 is now always captured: tunneled when the
  option is on, blackholed by Xray when it is off. This matches the older
  behavior and closes the leak.
- The Exit-IP check uses the service's actual local port, exposed as
  `TunnelService.localPort`.

## New
- **Diagnostics → Routing check.** Measures the public IPv4 address through the
  tunnel and directly (the app itself is outside the VPN), then states whether
  they differ: "traffic IS going through the tunnel" or "NOT". This verifies
  routing for the whole device instead of trusting the notification.

## Validation
52 JVM tests per flavor pass, including a new test that IPv6 is blackholed
when disabled and tunneled when enabled, and that the legacy config path is
unchanged. No physical device was available. versionCode 14.
No Xray core change.
