# SNI Tunnel 2.2.3 — bounded TUN connection tracking

A maintenance release. Desktop behavior, the Xray core, routing, DNS and the
user interface are unchanged.

- The tracker behind the TUN open-connection count is now capped at 4096
  entries with FIFO eviction. Previously a long session could grow the set
  without limit whenever the core's "connection ends" log lines were missed.
- The displayed connection count is unchanged while under the cap, and a new
  unit test covers the bound.
- Android phone and TV APKs in this release are the current signed 1.1.1
  builds (launch fix included) from the separate
  [Android release](https://github.com/belalhushelmy2-cmyk/SNI-Tunnel/releases/tag/android-v1.1.1).

Linux packages (portable archive, AppImage, Debian, Fedora, Arch, Solus,
AerynOS and offline installers), the Windows installer and the source archive
are rebuilt for this version. User configuration is preserved. See
TEST_RESULTS.md for validation and SHA256SUMS for download integrity.
