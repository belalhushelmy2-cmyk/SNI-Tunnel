# SNI Tunnel 2.2.8 - Linux helper connect fix

Hotfix for a Linux TUN-mode crash introduced in 2.2.7. No Xray core change.

- **Fixed: "cannot access local variable 'uplink'" on connect.** The Linux
  network helper logged the physical uplink before it had been determined,
  so every TUN-mode connect aborted immediately with a helper error. The
  helper now resolves the uplink and gateway first, then logs them.
- **Carries Android 1.1.8** (also in 2.2.7): automatic DoT/DoQ/UDP DNS
  fallback to DoH when a selected DNS transport cannot pass the tunnel,
  removal of media CDN domains (facebook.net/fbcdn.net) from the ad blocker,
  and remote UDP DNS routed through the tunnel.

Validated: Python packaging suite (27 tests) passes, pyflakes is clean, and
the full release pipeline gates every platform. See TEST_RESULTS.md and
SHA256SUMS.
