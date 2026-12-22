# SNI Tunnel 2.2.5 - stable health checks

Stability release. No Xray core, routing, DNS or feature behavior change.

- **Health check flapping fixed.** A single slow or timed-out verification no
  longer marks the tunnel DEGRADED or triggers a reconnect. A probe must fail
  three consecutive times before the tunnel is torn down and reconnected. The
  UI still shows DEGRADED after the first failure so it stays honest.
- **No probe pile-up.** A new health check is not started while the previous
  one is still running, so a slow probe cannot accumulate and stall the UI.
- **Longer, calmer probes.** The default verification timeout is 15 s (was 10)
  and the full-tunnel check uses the configured timeout per attempt.
- The lifecycle fixes from 2.2.4 (clean-slate connect, stall watchdog, bounded
  disconnect, teardown progress) are retained.

Validated on the user's Linux PC: full desktop suite passes (151 library tests
plus integration suites, 0 failures). See TEST_RESULTS.md and SHA256SUMS.
