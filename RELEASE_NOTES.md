# SNI Tunnel V2 3.0.0 - latency fixes and desktop reliability

Version bump from 2.2.9. No Xray or BadVPN core binary is changed: all fixes
are in the desktop source, generated configuration and Linux helper.

Platforms in this release: Linux x86_64 (AppImage, deb, RPM, Arch package and
Arch/Ubuntu offline installers), Windows x64 installer and portable ZIP, macOS
arm64/x86_64 DMGs, and FreeBSD amd64 package. Android APKs are not included in
this release.

## Desktop: faster MUX reuse and keepalive

- **Default MUX concurrency raised from 8 to 128 streams** in Rust profile
  defaults, VMess import, legacy profile migration, the saved-store migration
  and the Linux editor helpers. Existing version-1 stores that still contain
  the old default of 8 are migrated to 128 once; a later deliberate choice of
  8 is preserved.
- **Keep the MUX worker warm in the Linux helper.** Xray 1.6.1 closes an idle
  MUX worker after 16 seconds, forcing the next request through a fresh
  WebSocket/TLS handshake. `packaging/linux/network.py` now holds a quiet
  DNS-over-TCP stream through the SOCKS inbound while MUX is enabled, keeping
  normal browsing on the already-established worker. The keepalive stops and
  joins during normal teardown.

## Desktop: block QUIC/UDP-443 and DoT/853 by default

**Root cause.** The desktop generated no Xray routing rules, so the `block`
outbound existed but was never used. Apps send UDP/443 (QUIC) through TUN
(63,414 `accepted udp:*:443 [compat-socks >> proxy]` entries in
`~/.local/share/sni-tunnel-v2/sni-tunnel.log`), Xray 1.6.1 attempts to forward
it, and on servers that do not relay UDP/443 the app retransmits for seconds
before falling back to TCP. Direct-TCP latency stays normal while responses
are delayed — matching the user's "requests start immediately, responses take
long" symptom. Confirmed against the real core: Xray 1.6.1 accepts routing
rules (`xray run -test`: Configuration OK), blocks UDP/443 as
`[compat-socks -> block]`, and TCP/H2 continues to work (~0.3–0.5s on
Cloudflare via fr5 control endpoint) while UDP/53 DNS is unaffected.

**Fix** — no core change:
- `src/xray.rs:374-396` (`build_config_udp_with_caps`, used by modern/TUN and
  system-proxy configs): emit routing rules blocking `tcp,udp/853` (DoT bypass)
  and `udp/443` (QUIC) to the `block` blackhole outbound.
- `src/compat.rs:70-76` (legacy `compat::config` for unpinned VMess+WS+TLS):
  same routing rules added to the `routing.rules` array.
- `src/model.rs`: no new setting — block is unconditional, matching Android
  1.1.11 behavior (`Profile.java:141-148`).

## Desktop: health verify-loop self-trigger bug

**Root cause.** `packaging/linux/network.py`: `last_wall` was sampled
before `verify()` but never reset after it returned. A slow verify (>5s) made
`wall - last_wall > 5` set `NETWORK_CHANGED`, which then triggered an extra
verify ~15s later. Confirmed in the real log: slow verify at 02:51:31 (13s)
→ extra verify at 02:51:59; same at 02:56:34 (11s) → 02:57:00; 03:11:42
(16s) → 03:12:13.

**Fix:** `packaging/linux/network.py` — after `last_check =
time.monotonic()` in the verify loop, also set `last_wall = time.time()` so
time spent inside `verify()` does not look like a wake-from-sleep jump.

**Tests:** `packaging/linux/test_network.py` — `VerifyLoopTests`
(`test_slow_verify_does_not_false_wake_from_sleep`,
`test_wake_from_sleep_still_detected_without_slow_verify`).

## Packaging and release workflow

- Packaging scripts now read the version from `Cargo.toml` instead of
  hardcoding 2.2.9 (Linux AppImage, RPM, offline installers, macOS/FreeBSD
  native packages).
- Windows version resources and NSIS uninstall metadata are generated from
  the same version.
- The release workflow builds Linux, Windows, Arch, Fedora, macOS and FreeBSD
  from one source commit and publishes them together. Android is excluded from
  this release.
- The bundled Xray 1.6.1/BadVPN binaries remain byte-for-byte unchanged.

## Validation

- `cargo test --lib`: 154 tests (152 before + 2 routing-rule tests)
- `python3 test_network.py`: 23 tests (21 before + 2 verify-loop tests)
- `xray run -test` on generated configs with routing rules: Configuration OK
- Lab A/B on real server (isolated TUN netns, Xray 1.6.1, BadVPN tun2socks):
  with block rules, UDP/443 shows `[compat-socks -> block]`, UDP/53 DNS and
  TCP/H2 continue to work; H3 (QUIC) is correctly prevented.
- GitHub Actions builds and smoke-tests all platforms listed above before
  publishing the release.

---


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
