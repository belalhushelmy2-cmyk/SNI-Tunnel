# SNI Tunnel 2.2.4 - connection lifecycle

Stability release for connect and disconnect. No Xray core, routing, DNS or
feature behavior change.

- **Clean slate before every connect.** A leftover core, helper, TUN device or
  system proxy from a previous attempt is now torn down before connecting.
  Previously Connect could silently do nothing (and auto-reconnect never ran)
  when stale state remained.
- **No more endless "connecting securely".** A connect phase that makes no
  progress for 180 seconds is stopped and reported instead of spinning forever.
- **Bounded disconnect.** The helper stop grace period is 8 seconds and
  emergency recovery is capped at 20 seconds, so Disconnect cannot wait on an
  unanswered authorization prompt indefinitely.
- **Bounded downloads.** Core downloads have connect and overall timeouts.
- **Visible teardown progress** for the helper, network protection, system
  proxy and core steps.
- Android phone and TV APKs are the current signed 1.1.7 builds (installed
  from the release that carries them).

Validated on the user's Linux PC: full desktop suite passes (151 library tests
plus integration suites, 0 failures) and the GUI build launches and stays
running. Rapid GUI toggling still requires a human at the running app. See
TEST_RESULTS.md and SHA256SUMS.
