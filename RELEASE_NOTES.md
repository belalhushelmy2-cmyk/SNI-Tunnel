# SNI Tunnel 2.2.0 — use the link exactly as you got it

This release is about **not editing share links**. A `vmess://` or `vless://`
link that used to need manual changes (a different SNI, a certificate pin, a
hard-coded IP, MUX switched on) now connects as written.

- **Blocked DNS is repaired.** When the local resolver returns `NXDOMAIN` for
  the server name, the name is resolved through DNS-over-HTTPS (Cloudflare,
  Google, `1.1.1.1`) and that address is dialed. SNI and WebSocket Host stay
  exactly as the link says.
- **A certificate that does not cover the SNI is pinned for the session.**
  This is the normal case for SNI-fronted links: the handshake says
  `ea.com`, the server presents its own certificate. Instead of failing
  verification, the certificate the server actually presents is fetched once
  and pinned for that session (trust-on-first-use). A later certificate swap
  is still rejected. The pin is never written to the stored profile.
- **Flaky endpoints are multiplexed.** When a server accepts only some of its
  TLS handshakes, MUX is switched on so new requests reuse a live connection
  instead of rolling the dice each time.
- **VLESS works on Linux.** The Linux session no longer forces every
  connection through the legacy VMess-only document; VMess, VLESS and Trojan
  all use the same outbound builder on every platform. NetMod 1.6.1
  compatibility remains an explicit, opt-in setting.

### VLESS REALITY

VLESS links with `security=reality` (`pbk`, `sid`, `spx`, `flow`) are imported,
exported and generated into `realitySettings` without losing any field. REALITY
needs a modern Xray core: the desktop app downloads **Xray 26.3.27** for that.
The native 1.6.1 core shipped in the Linux package supports ordinary VLESS
over TCP/WebSocket/TLS but **cannot run REALITY**; use a TLS VLESS link there,
or install a newer core.

Repairs are automatic but can be turned off with `auto_repair: false` in the
settings file. The log prints every repair it makes. The link itself is never
modified on disk.

Desktop Xray, routing, DNS settings, profiles, the TUN datapath and the Android
phone/TV 1.0.6 APKs are unchanged. macOS and FreeBSD previews remain available
in the [previous release](https://github.com/belalhushelmy2-cmyk/SNI-Tunnel/releases/tag/v2.1.5).

Linux downloads include the portable archive and source zip. The portable
archive is used by the existing terminal installer/updater; user configuration
is preserved. This release ships the native 1.6.1 core from the previous
package, unchanged.

See TEST_RESULTS.md for validation and SHA256SUMS for download integrity.
