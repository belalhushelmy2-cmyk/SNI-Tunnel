# SNI Tunnel 2.2.6 - faster, stable connections

Performance and stability release. No Xray core, routing, DNS or feature behavior change.

- **Faster connect.** TLS repair probes run in parallel (2 at 4 s) instead of
  sequentially (3 at 6 s); certificate pinning timeout 8 s -> 4 s; verification
  probe 25 s -> 15 s. Typical connect for a certificate-mismatched server drops
  from ~20 s to ~8 s.
- **Stable health checks.** A single slow or timed-out verification no longer
  marks the tunnel DEGRADED or triggers a reconnect; three consecutive
  failures are required. No probe pile-up.
- **No more endless "connecting securely".** A connect phase with no progress
  for 180 s is stopped with a definite error instead of spinning forever.
- **Bounded disconnect.** Helper stop grace 8 s, emergency recovery 20 s.
- **Clean slate before every connect.** Leftover core/helper/TUN/proxy state
  is torn down first.

Validated on the user's Linux PC: full desktop suite passes (151 library tests
plus integration suites, 0 failures). See TEST_RESULTS.md and SHA256SUMS.
