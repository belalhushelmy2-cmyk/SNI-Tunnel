# SNI Tunnel for Android 1.1.10

Connect reliability and IPv4-preference fixes.

## Fixed
- **Connect no longer depends on the IPv6 path.** The connection check now
  dials the IPv4 address of its test hosts (TLS still uses the real name), so
  a broken IPv6 path can no longer abort an otherwise working connect.
- **The core prefers IPv4 while IPv6 is off.** The generated DNS config sets
  `queryStrategy: UseIPv4` when IPv6 is disabled, so the tunnel's own dials
  never wait on AAAA attempts that would be blackholed.
- DoH preset servers use IP-literal URLs (`https://1.1.1.1/dns-query`), so DNS
  never depends on a bootstrap lookup that can hang when DNS is broken.

## Reminder
- If Android Settings -> Network -> Private DNS is set to a strict host,
  Android sends all DNS over TLS on port 853, outside the app's control.
  Set it to Automatic.
- DoH is the most compatible remote DNS type through this tunnel.
