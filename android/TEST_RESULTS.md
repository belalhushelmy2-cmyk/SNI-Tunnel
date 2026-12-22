# Android 1.1.7 validation — 2026-12-22

- While IPv6 is off, the DNS outbound now answers AAAA with an empty result
  (asserted in the config test) in addition to blackholing ::/0, so apps do not
  wait on unreachable IPv6 connections. Legacy config output is unchanged.
- 54 JVM tests per flavor pass; lint and signed release assembly pass.
- versionCode 15. No Xray core change.

# Android 1.1.6 validation — 2026-12-22

- New config test: with IPv6 disabled the generated routing contains a ::/0
  blackhole rule and a block outbound; with it enabled (and on the legacy
  config path) no ::/0 rule is emitted. The VPN builder always adds the IPv6
  address and route so Android cannot leak IPv6 around the tunnel.
- Routing check compares `Probe.exitIp` (through the local SOCKS) with
  `Probe.directIp` (outside the VPN) and reports the verdict.
- 52 JVM tests per flavor pass; lint and signed release assembly pass.
- versionCode 14. No Xray core change.

# Android 1.1.5 validation — 2026-12-22

- New Robolectric tests: the Connect action reads Disconnect when the tunnel
  is active and verified, and the Usage screen renders its animated chart.
- 50 JVM tests per flavor pass; lint and signed release assembly pass.
- Animations are property animations on standard views (screen entrance,
  ripple backgrounds, state-chip pulse, tab icon scale, chart growth) and are
  cancelled when their views are detached.
- versionCode 13. No Xray core change.

# Android 1.1.4 validation — 2026-12-22

- Id repair: `ProfileDuplicatesTest` verifies that shared local ids are made
  unique on load, the first entry (and the selection) keeps its id, and a
  second pass reports no change.
- Blank names fall back to the address; duplicate detection and first-order
  preservation remain covered.
- 48 JVM tests per flavor pass; lint and signed release assembly pass.
- versionCode 12. No Xray core change.

# Android 1.1.3 validation — 2026-12-22

- Live end-to-end test with the pinned Xray 26.10.21 and a real VMess profile:
  the profile's generated config first failed on the certificate name
  (`valid for fr5.taskflowhub.org, not ea.com`) and on WebSocket ALPN `h2`.
- With the app's fixes (WS ALPN limited to `http/1.1`, verification name set to
  the dial host) the generated config returned the server's public IP through
  both the SOCKS inbound and the HTTP mixed inbound, with zero core errors.
- The app's own `Probe.verify` returned 830 ms and `Probe.verifyDns` passed
  against that live tunnel.
- 46 JVM tests per flavor pass, including `TlsRepairTest`, the ALPN/`scy`
  config test, toggle, duplicate and Robolectric launch tests.
- No physical device was available. versionCode 11.

# Android 1.1.2 validation — 2026-12-22

- Toggle regression test: a Robolectric test taps "Show in the bottom bar" and
  asserts the switch reflects the saved value afterwards.
- Duplicate detection is unit tested (`ProfileDuplicatesTest`): identical
  servers are detected regardless of name/local id; different addresses are
  kept; first-occurrence order is preserved.
- Automatic TCP ping is capped at four concurrent probes and updates only its
  own row.
- 43 JVM tests per flavor pass; lint and signed release assembly pass.
- versionCode 10. Xray core unchanged.

# Android 1.1.1 validation — 2026-12-22

- Fixes the 1.1.0 launch crash (the bottom bar was built before the theme).
- New `LaunchTest` runs `MainActivity` under Robolectric for both flavors,
  opens the Settings tab and asserts the device-ID card renders. A launch
  regression now fails the unit suite.
- 40 JVM tests per flavor pass; lint and signed release assembly pass.
- versionCode 9, versionName 1.1.1; same retained release key.

# Android 1.1.0 validation — 2026-12-22

- 37 JVM tests per flavor pass (`testPhoneDebugUnitTest`, `testTvDebugUnitTest`);
  debug and signed release assembly and both lint tasks pass with zero errors.
- `AdvancedConfigTest` generated every DNS-mode configuration and validated each
  with the pinned Xray 26.10.21 binary (`xray run -test`) via `XRAY_TEST_BINARY`.
- The same tests confirm TLS fragment uses `finalmask.tcp` (never the ignored
  `tlsFragment` sockopt), TCP Fast Open, a mixed HTTP/SOCKS5 inbound with
  optional password auth, ad/QUIC blackhole rules, VMess → VMess `dialerProxy`,
  and that legacy `config(port)` output is unchanged.
- Signed APKs verify with apksigner; the retained release certificate digest is
  7fdde04789f27c710aee29c7ae824bbb3940840af061474e137ded5a196c561c.
- No physical device, emulator or live VPN session was available in this
  environment; device-side forwarding, VPN permission flows and hotspot behavior
  are covered by code paths and unit tests only.

# Android 1.0.6 CPU wake-lock validation — 2026-10-27

- Signed phone/TV release builds passed with 33 JVM tests per flavor and zero
  lint errors. Both signing certificates match 1.0.5; versionCode is 7.
- API 35 emulator, both flavors: no CPU lock when disconnected; current
  PARTIAL_WAKE_LOCK with the application-specific TunnelCpu tag when connected.
- With the display asleep, both flavors retained the lock while the separate-UID
  probe resolved the fixture hostname and verified a complete 2 MiB payload/hash.
  The display remained asleep; this controlled transfer is not a WAN benchmark.
- Disconnect released the lock on both flavors. A failed synthetic localhost
  startup on TV also released it; both flavors share the same service lifecycle.
- Cleanup releases the lock in finally blocks on finish and onDestroy. Reconnect
  retains the existing service-owned lock without increasing a reference count.
- Reproduction steps: test-support/README.md. Physical OEM standby policies and
  battery optimization behavior remain unverified.

## Earlier validation

# Android 1.0.5 UI validation — 2026-10-24

- Signed phone and TV release builds passed; 33 JVM tests per flavor and zero
  lint errors. Both signatures match 1.0.4; application IDs retained, versionCode 6.
- API 35 emulator: adb install -r upgraded both existing apps while retaining
  synthetic profiles. Six pages reached using phone menu and TV sidebar.
- Tall display-cutout overlay: phone menu is below the notch and opens on one tap.
- TV D-pad moved native focus between controls. The new metric cards show their
  full totals without resizing; phone uses two columns and TV uses four.
- Phone and TV imported and selected a synthetic profile, edited Allow insecure,
  saved and reopened it to verify persistence. No real profile credentials used.
- Changes are presentation-only. The 1.0.4 DNS/transfer and TLS fallback code is
  retained byte-for-byte; earlier controlled networking evidence is below.

Physical-device networking/remote behavior remains unverified. Emulator UI checks
are not evidence about the user's server or WAN speed.

## Earlier validation

# Android 1.0.4 validation — 2026-10-24

- Signed phone/TV release builds passed; 33 Java tests per flavor (66 executions),
  zero lint errors. Existing application IDs/signing identity retained; versionCode 5.
- A separate-UID Android test app reproduced the 1.0.3 failure: proxy HTTPS
  succeeded but hostname resolution failed when the synthetic server dropped UDP.
- With 1.0.4, both flavors resolved the fixture hostname and downloaded 2 MiB
  with SHA-256 91d3beb88a9b2f778a6c44a1c53b63d3c79931845a9aef84b3fb414610bd1938.
  The payload was loopback-only; these timings are not WAN performance evidence.
- Both flavors also passed the TLS 1.3 rejection → TLS 1.2 discovery → native
  Xray TLS 1.2 forwarding regression. Disconnect/cleanup completed.
- Nine new tests cover DNS routing through VMess without a freedom/direct
  outbound, preserving profile fields, reply ID/header validation, classified
  DNS failures and rate/total continuity across core recovery.
- Reproduction sources are in [test-support](test-support/README.md); the test-only
  networkprobe package is never part of the phone or TV release APK.

Physical phone/TV, the user's real server and custom Private DNS providers remain
unverified. Probe success describes the measured proxy/DNS path, not every app's
route. No private profile/UUID/signing key is included in release artifacts.

## Earlier validation

# Android 1.0.3 validation — 2026-10-23

- Signed release phone/TV builds succeeded; 24 Java tests per flavor passed
  (48 executions), zero lint errors. Signing identities match 1.0.2; versionCode 4.
- Regression tests cover bounded discovery retries, TLS 1.2 fallback propagation
  into Xray configuration, no saved-profile mutation, strict/explicit-pin bypass,
  failure without creating a pin, and current-stage error classification.
- API 35 emulator phone and TV: a controlled frontend rejects every ClientHello that
  offers TLS 1.3. Normal discovery is rejected, TLS 1.2 discovery succeeds,
  and Xray's native TLS 1.2 path then verifies HTTPS and forwards an ordinary
  Android shell HTTP request through VMess/WebSocket/TLS. Disconnect passed.
- The controlled test caught browser-fingerprint handshakes continuing to offer
  TLS 1.3 despite protocol limits. TLS 1.2 fallback now selects native TLS with
  the session pin; normal configured fingerprints are unchanged.

Physical device/network behavior and real-user VMess forwarding remain unverified.
No real server credentials or real-profile diagnostics are included in artifacts.

## Previous validation

# Android 1.0.2 validation — 2026-10-23

- Signed phone/TV release builds succeeded; 19 JVM tests per flavor passed
  (38 executions), zero lint errors. Existing localization/banner warnings and
  expected warnings for explicit insecure certificate discovery remain.
- Both signatures match 1.0.1; versionCode 3. `adb install -r` updated both
  existing emulator apps while retaining their profile stores.
- API 35 x86_64 phone with the tall display-cutout overlay: menu button starts
  below the cutout/status bar and opens the drawer with one click.
- Phone: edited a synthetic TLS server, enabled Allow insecure, saved/reopened
  the editor and verified the switch remained checked. Connected and forwarded
  an ordinary Android shell HTTP request through a self-signed VMess/WS/TLS
  endpoint with independent custom SNI/Host. Disconnected successfully.
- TV landscape: the same edit/save/reopen and self-signed VMess/WS/TLS
  forwarding check passed, followed by Disconnect.
- The insecure compatibility path discovers a session-only leaf pin, preserving
  saved server fields. Strict TLS and explicit pins bypass discovery, covered
  by regression tests. Unresolved insecure configurations cannot start Xray.

Physical notched devices and physical TV remote behavior remain unverified.

## Previous 1.0.1 validation

# Android 1.0.1 validation — 2026-10-23

Build: JDK 21, Gradle 8.11.1, SDK/build tools 35. Minimum API 29, target 35,
arm64-v8a/x86_64. Signed phone and TV APKs built with zero lint errors.

- Fifteen Java regression tests passed for each flavor (30 executions): imports,
  independent dial/SNI/Host, atomic batch rejection, UUID/port/transport validation,
  verification-name/pin handling, refusal to silently enable unverified TLS, and
  redaction/bounded event history.
- apksigner verified both APKs. Their signing certificate matches both 1.0.0
  APKs; `adb install -r` updated existing emulator installations and retained data.
- API 35 x86_64 emulator: both phone drawer and TV sidebar reached Overview,
  Servers, SNI profiles, Activity, Settings and Diagnostics with one click.
- Both flavors appended a synthetic profile, searched it, selected Use and
  displayed the selection in Overview. Existing synthetic profiles were kept.
- Both flavors verified actual HTTPS through Xray before enabling Android VPN,
  forwarded an HTTP request from the Android shell UID through VMess to an
  isolated host endpoint, and disconnected successfully.
- A self-signed VMess/WebSocket/TLS server with custom SNI was rejected without
  a trusted certificate pin. Activity showed the certificate error and no
  device VPN interface was left active after failed startup.
- With an explicit SHA256 leaf certificate pin, the same controlled endpoint
  connected with independent custom SNI / WebSocket Host and forwarded an
  ordinary test request through VMess/WebSocket/TLS. The test server also
  recorded UDP DNS forwarding to 1.1.1.1:53.
- APKs bundle pinned Xray 26.10.21 / Hev 2.19.1 and license texts. No credentials
  or signing keys are included. Native ARM64 ELF LOAD alignment was checked at
  16 KB. Desktop connections/profile stores were not used as test credentials.

Limits: standard Android emulator, not physical phones/TVs or Google TV launcher
images. Real-user servers, OEM battery/network behavior, older API-level runtime
coverage, IPv6 leak/forwarding proof, Wi-Fi/cellular handoff and long soak remain
unverified. The user's exact screenshot error was not reproduced with their
credentials; certificate rejection is a demonstrated failure mode and errors
are now visible rather than hidden. English/localization/vector-banner lint
warnings remain. No persistent Android lockdown or Play Store publication.

Previous 1.0.0 results/artifacts remain in the earlier source revision/output
folder. This report describes the modified 1.0.1 build only.
