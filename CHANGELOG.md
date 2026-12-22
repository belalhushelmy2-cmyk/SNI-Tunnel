# 2.2.4 - connection lifecycle

- Start every connect from a clean slate: a leftover core, helper, TUN device or
  system proxy from a previous attempt is torn down first instead of silently
  blocking Connect (which also made auto-reconnect a no-op).
- A connect phase with no progress for 180 s is stopped with a definite error
  instead of spinning on "connecting securely" forever.
- Bounded teardown: 8 s helper stop grace, 20 s emergency recovery, and
  connect/overall timeouts on the core download.
- Teardown reports each slow step so Disconnecting visibly progresses.
- Android phone/TV APKs are the current signed 1.1.7 builds.
No Xray core or user-facing feature change.

# 2.2.3 — bounded TUN connection tracking

- Cap the tracked open-connection set at 4096 entries with FIFO eviction. A
  long TUN session that missed "connection ends" log lines previously grew the
  set without bound. The displayed connection count is otherwise unchanged.
- No Xray core, routing, DNS, proxy or UI behavior changes. A unit test covers
  the cap and existing connection-count tests still pass.
- Android APKs in this release are the current signed 1.1.1 phone and TV
  builds from the separate Android release.

# 2.2.2 — Linux TUN certificate pins

- Build the Linux TUN document with the modern outbound builder when a profile
  carries a certificate pin. The privileged helper used the legacy VMess-only
  compatibility document, which refuses pins, so a repaired link aborted with
  "Linux TUN: NetMod 1.6.1 cannot preserve an explicit certificate pin". The
  1.6.1 core now receives `allowInsecure` (with a warning) and Xray 26
  receives `pinnedPeerCertSha256`.
- Keep the private SOCKS inbound UDP-capable in every TUN document; the helper
  proves a SOCKS5 UDP association before it installs any route.

# 2.2.1 — TUN mode DNS repair

- Run the link-repair pass **before** TUN setup in the connection engine. The
  Linux TUN path resolves the server to exempt it from the routing table; with
  a blocked local resolver that happened before DNS-over-HTTPS repair and
  aborted the connection with "Server DNS unavailable: [Errno -2]".
- Reuse the repaired endpoint for recovery attempts, so reconnects do not
  repeat the original lookup failure.

# 2.2.0 — unedited links and VLESS

- Repair imported links at connect time instead of asking for edits:
  DNS-over-HTTPS when the local resolver is blocked, a session certificate pin
  when the link's SNI is not covered by the server certificate, and MUX when
  the endpoint drops handshakes.
- Add VLESS REALITY: import, round-trip export and `realitySettings` generation
  for `pbk`, `sid`, `spx` and `flow`.
- Use the modern Xray outbound builder on Linux for VMess, VLESS and Trojan;
  the legacy VMess-only compatibility document is no longer forced there.
- Emit the certificate trust setting in the spelling the installed core
  understands: `allowInsecure` for the native 1.6.1 core,
  `pinnedPeerCertSha256` for Xray 26. WebSocket Host headers keep the legacy
  string form so both cores accept the same configuration.
- Add `auto_repair` to settings (on by default), DNS-over-HTTPS and repair
  modules, and regression tests for REALITY parsing/config generation and
  certificate-error classification.

# Fedora RPM packaging for desktop 2.1.5

- Publish a native x86_64 RPM with complete Fedora runtime dependencies and bundled
  Xray/BadVPN components, app launcher and icon.
- Use library capabilities for Wayland/EGL/GL dependencies across package splits.
- Detect and update existing Fedora RPM installations through DNF.
- Add Fedora installation/reinstallation checks to the release workflow.

# Android / Android TV 1.0.6 — CPU wake lock

- Keep a service-owned partial CPU wake lock during VPN setup, forwarding and recovery.
- Release it on disconnect, startup failure, VPN revocation and destruction.
- Preserve normal screen-off behavior, profiles and application signing identities.

# 2.1.5 — compact desktop and arranged Android/TV screens

- Restore the earlier desktop overview hierarchy with restrained teal/navy styling.
- Keep fixed-size health/metric cards, full-width traffic bars and a latency chart switch.
- Retain native single-click/keyboard navigation, scrolling, configuration and callbacks.
- Group Android/TV connection, server, import and settings controls; add consistent
  focus states, a compact notch-safe menu and readable metric cards.
- Bump Android to 1.0.5 (versionCode 6), preserving signing and profile storage.
- No networking/core changes in either platform.

# 2.1.4 — stable dashboard cards and measured latency history

- Restore paired download/upload bars using actual traffic statistics.
- Keep metric cards, health tiles and status indicators at stable sizes as values change.
- Add a last-60-probe DNS + TCP latency graph using the existing three-second reader;
  failed probes leave gaps and changing server clears history. No additional probes.
- Preserve the centered button icons, every page, all settings and desktop networking.
- Include the signed Android/TV 1.0.4 DNS repair from 2.1.3 unchanged.

# 2.1.3 — desktop interface and Android 1.0.4

- Implement the premium navy reference layout with reusable Slint components,
  bundled Inter typography, rounded cards, blue accents and readable navigation.
- Show existing health verdicts and measured traffic in seven indicators and a
  bounded native graph; leave disconnected graphs empty.
- Retain every page and backend action with single-click/keyboard navigation,
  server search, tooltips, responsive scrolling and HiDPI support.
- Translate Android UDP DNS to TCP through VMess and verify the DNS response.
- Display measured packet-forwarder rates and cumulative recovery-safe totals.
- Add a separate-UID test app and a TCP-only server regression fixture.

# 2.1.0 — connection health and recovery

- 60-second full-tunnel checks compare explicit proxy and ordinary IPv4 exits, fresh DNS replies, routes and TUN traffic. Probe responses and deadlines are bounded; IPv6 protection is checked without an external IPv6 request.
- Checks use independent providers, preserve a verified session exit baseline, and never use the VMess dial address as exit evidence.
- Linux netlink and Windows interface/route notifications trigger coalesced checks. Core exits remain immediate failure signals; disconnect cancels scheduled recovery.
- Bounded reconnect delays start at 1, 2, 4, 8 and 15 seconds with jitter. Linux pauses retries while the physical network is unavailable.
- Linux nftables and Windows dynamic WFP guards survive core restart and enforce output policy independently of TUN routes. Disconnect releases application-owned protection.
- Connection Health settings/panel, Verify Now, Reconnect Now, emergency disconnect, native desktop notifications and in-app notification history.
- Existing server credentials, SNI, transport, MUX and explicit preferences are preserved; pinned cores are unchanged.

# SNI Tunnel V2 — 2.0.0

- Native Slint interface on Windows and Linux, with an original dark visual identity,
  vector navigation, connection overview, measured traffic history, compact metrics,
  server sorting/search, a scrollable dashboard at short window heights, and a
  scrollable configuration editor.
- Independent V2 application data, autostart entries, installers and installation paths.
  Previous profiles are never edited in place.
- Non-destructive migration with verified original-byte backups, credential preservation,
  profile-count checks and complete save/reload comparison.
- Linux Slint TUN sessions delegate to the existing separately elevated Python/Xray/
  BadVPN helper. The interface remains unprivileged. The shared helper lock prevents
  old and new Linux TUN sessions from owning sni0 simultaneously.
- GNOME/Cinnamon proxy adapter captures settings before changes and restores only
  values still owned by this session; unsupported desktops expose manual proxy/TUN use.
- Linux DNS preferences reach the helper; externally changed resolver settings remain
  protected during restoration.
- Bounded recovery distinguishes degraded forwarding, unavailable physical routes,
  helper exits and fatal configuration errors. Manual disconnect cancels recovery.
- UUID visibility controls, inline basic validation, unsaved-edit confirmation,
  settings-save rollback, and preservation of extended VMess import/export fields.
- Software rendering on Linux, bounded traffic history, deferred hidden-log rendering,
  and removal of a synchronous core probe from the editor-opening path.

See TEST_RESULTS.md for executed tests and outstanding release gates. An installer
build is not proof that a VPN works on every supported operating system.

- AppImage distribution with the native V2 interface, hash-verified payload cache
  outside FUSE, and autostart entries that retain the AppImage path.

- Sidebar navigation responds to the first click, including icon/row padding hits;
  centered icons, labels and selection markers retain identical row geometry.


## Android phone and TV 1.0.0 — 2026-10-23

Added a separate native Android project with phone and TV flavors, VMess imports,
independent SNI/Host configuration, Keystore AES-GCM profile storage, foreground
VpnService, official SHA256-pinned Xray/Hev runtimes, real HTTPS health checks and
manual disconnect cleanup. Android 10+ / arm64-v8a and x86_64; TV Leanback entry,
landscape UI and D-pad focus. Signed APKs built locally with a retained private
key; no secrets committed. Both release lint gates passed; eight unit tests per
flavor passed. API 35 x86_64 emulator: both installs/launches, import, VPN consent,
synthetic VMess TCP forwarding, health verification and disconnect passed; TV
UDP DNS and phone process-restart profile retention passed. Physical devices,
IPv6/handoff/soak and Play Store distribution remain untested. See
android/TEST_RESULTS.md for exact scope. Desktop release assets are unchanged.


## Stability and matching Android workflow — 2.1.1 / Android 1.0.1

Fixed Linux socket timeouts accidentally divided by six, introduced a 60-second
sustained diagnostic-failure window and 15-second event/retry spacing, retained
connected controls during degraded health, refreshed a changing egress baseline
only after current verification, and kept route/firewall integrity repair prompt.
A portable local hotfix was staged without restarting the user's active session.
131 Rust tests passed (5 opt-in tests ignored), plus 21 helper tests. Release
version metadata/packages advance to 2.1.1; previous release assets are preserved.

Android 1.0.1 adds the six desktop menu sections, individual server actions,
separate SNI profiles, complete editor, diagnostics/events and saved monitoring/
recovery preferences. Startup verifies forwarding before creating device VPN.
Two-provider bounded probes, explicit verification name / trusted leaf pin,
credential-redacted core logs, independent stats and bounded retained-VPN
recovery replace the single-page generic-failure workflow. Fifteen unit tests
per flavor and both lint gates passed. API 35 emulator checks passed for both
menus, append/search/Use, proxy + ordinary TCP forwarding and disconnect;
untrusted custom-SNI TLS failed before VPN capture and an explicitly pinned
VMess/WebSocket/TLS test forwarded correctly. APK signatures match 1.0.0.
See android/TEST_RESULTS.md for exact scope and physical-device limitations.

Release CI also gates Android unit/lint/build checks and validates the locally
tested, signed APKs against android/release-assets.json before publication.
Publication is pending the workflow's successful final gates at this checkpoint.

## Android 1.0.2

- Added per-server Allow insecure to phone and TV editors, with desktop-compatible
  unauthenticated session-certificate discovery. Explicit trusted pins take precedence.
- Phone header and drawer now respect system bars and camera cutouts.
- Retained signing identity; versionCode 3 supports updates over 1.0.1.

## Android 1.0.3

- Retry insecure TLS certificate discovery, with two TLS 1.2 fallback attempts.
- Keep a successful TLS 1.2 fallback on Xray's native TLS path, which honors
  protocol limits; browser fingerprints are unchanged on normal connections.
- Retain any presented leaf certificate for the explicit insecure session if
  the remote closes after sending it. Forwarding must still verify before VPN.
- Show discovery-stage progress and errors; classify current-stage failures
  without stale certificate errors from previous connections.

## Desktop performance work — 2.1.2

- Coalesce buffered HTTP request headers/body to avoid measured delayed-ACK
  stalls. Count that forwarded data in upload statistics.
- Add optional local relay performance modes with bounded 8/64 KiB buffers;
  preserve the default and all server/security/network preferences.
- Own accepted proxy tasks and cancel them on stop; release connection counters
  on cancellation instead of leaving stalled handshakes behind.
- Stagger dual-stack diagnostic/TLS connections, with four concurrent attempts
  at most and the original caller deadline. Report DNS + TCP timing honestly.
- Add local-only checkpoint benchmarks and performance reports, documenting
  throughput tradeoffs and the local-proxy-only scope. Bundle the measured
  changes in versioned desktop installers; retain pinned cores and profiles.
