# Android UI update — progress log

A five-minute snapshot appends the current repository state here automatically.
Narrative entries are added at each milestone.

## 2026-12-22 — start

- Scope: phone APK only. Xray core binary remains untouched; changes are confined
  to `android/` (plus a later read-only desktop review).
- Baseline: `testPhoneDebugUnitTest`, `testTvDebugUnitTest`, `assemblePhoneDebug`
  pass with the checked-in toolchain.
- Added so far: expanded `AppSettings`, `TunnelOptions`, `DeviceId` (offline QR),
  `UsageStore`, `Theme`, navigation icons, and a first pass at the new
  screenshot-based `MainActivity`.
- Next: fix compile errors, wire Xray config options, quick tile, service changes,
  tests, then build and publish.

## Milestone — 1.1.0 code complete and validated

- New screenshot-based phone UI with working bottom navigation, searchable
  settings, device ID/QR, themes, usage chart and all settings screens.
- Real behavior: Xray config options (finalmask TLS fragment, tcpFastOpen,
  mixed inbound with auth, blackhole ad/QUIC rules, VMess chain via dialerProxy,
  DNS modes), per-app routing, IPv6/private bypass, proxy-only mode, hotspot
  auto-connect, Quick Settings tile, battery saver, notification speed,
  automatic server selection by TCP latency.
- Root/Shizuku sharing options are disabled when the device cannot support
  transparent forwarding (real detection); no fake toggles.
- Unit tests: 37 total across both flavors; `AdvancedConfigTest` validates all
  four DNS configs against the real pinned Xray 26.10.21 `run -test`.
- Signed phone and TV APKs built in `/home/belal/Projects/outputs/android/1.1.0`;
  apksigner verifies the retained release key.
- Pending: desktop Linux review findings, then release publication.

## Milestone — final mobile fixes

- Fixed the main-thread TCP auto-selection (would have thrown
  NetworkOnMainThreadException), the service constructor touching SharedPreferences
  before the Context was attached, and day-boundary handling in usage history.
- Public-route table now exactly excludes private, loopback, link-local and
  reserved IPv4 space; verified by a unit test.
- Replaced informational-only controls: per-app language opens Android settings,
  the Quick Settings row requests the real tile, hotspot auto-connect probes the
  gateway proxy port, and root/Shizuku sharing rows are disabled unless usable.
- Proxy-only mode now measures this app/core UID traffic with TrafficStats;
  usage writes are batched; notification updates are de-duplicated.
- Added QUERY_ALL_PACKAGES so per-app routing lists every installed app.
- 38 tests per flavor pass; signed phone/TV APKs rebuilt.

## Milestone — published

- Committed as c0989ec and released as `android-v1.1.0`:
  https://github.com/belalhushelmy2-cmyk/SNI-Tunnel/releases/tag/android-v1.1.0
  with phone APK, TV APK, SHA256SUMS and README. The desktop 2.2.2 release
  remains the repository's "Latest"; this release is Android-only.
- Separate desktop commit ea5d1fe bounds the tracked-connection set in
  `src/stats.rs` (unit tested). Desktop cargo check passes; full device testing
  was not possible in this environment.
- The five-minute snapshot automation was paused after nine snapshots.

## Milestone — 1.1.1 launch fix

- The first 1.1.0 build crashed on launch: the bottom bar was built before the
  theme, a null dereference. Fixed by resolving the theme first.
- Added Robolectric `LaunchTest` (starts MainActivity in both flavors, opens
  Settings, asserts the device-ID card). 40 tests per flavor pass.
- 1.1.1 (versionCode 9) published; 1.1.0 marked pre-release/superseded.
- Desktop 2.2.3 release (bounded connection tracking, Android 1.1.1 APKs
  carried alongside) is running through the repository's GitHub Actions
  release workflow; nothing desktop-related was built on this laptop.


### Snapshot 2026-12-22T03:38:05+02:00

Changed files:
 M android/app/build.gradle
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml

Diff stat (tracked):
 android/app/build.gradle                           |    1 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  183 +++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1130 ++++++++++++++++----
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  162 ++-
 packaging/linux/network.py                         |   52 +-
 6 files changed, 1354 insertions(+), 250 deletions(-)


### Snapshot 2026-12-22T03:43:05+02:00

Changed files:
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java

Diff stat (tracked):
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    4 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1193 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  171 ++-
 packaging/linux/network.py                         |   52 +-
 7 files changed, 1431 insertions(+), 255 deletions(-)


### Snapshot 2026-12-22T03:48:05+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    4 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1193 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  171 ++-
 packaging/linux/network.py                         |   52 +-
 9 files changed, 1459 insertions(+), 256 deletions(-)


### Snapshot 2026-12-22T03:53:05+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    4 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1193 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  171 ++-
 packaging/linux/network.py                         |   52 +-
 9 files changed, 1459 insertions(+), 256 deletions(-)


### Snapshot 2026-12-22T03:58:05+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    4 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1193 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  185 ++-
 packaging/linux/network.py                         |   52 +-
 9 files changed, 1473 insertions(+), 256 deletions(-)


### Snapshot 2026-12-22T04:03:05+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
 M src/stats.rs
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    4 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1257 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  207 +++-
 packaging/linux/network.py                         |   52 +-
 src/stats.rs                                       |   46 +-
 10 files changed, 1604 insertions(+), 257 deletions(-)


### Snapshot 2026-12-22T04:08:07+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
 M src/stats.rs
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    6 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1259 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  207 +++-
 packaging/linux/network.py                         |   52 +-
 src/stats.rs                                       |   46 +-
 10 files changed, 1608 insertions(+), 257 deletions(-)


### Snapshot 2026-12-22T04:13:05+02:00

Changed files:
 M android/README.md
 M android/TEST_RESULTS.md
 M android/app/build.gradle
 M android/app/src/main/AndroidManifest.xml
 M android/app/src/main/java/com/snitunnel/app/AppSettings.java
 M android/app/src/main/java/com/snitunnel/app/MainActivity.java
 M android/app/src/main/java/com/snitunnel/app/Profile.java
 M android/app/src/main/java/com/snitunnel/app/TunnelService.java
 M packaging/linux/network.py
 M src/stats.rs
?? android/ANDROID_UI_PROGRESS.md
?? android/app/src/main/java/com/snitunnel/app/DeviceId.java
?? android/app/src/main/java/com/snitunnel/app/QuickTileService.java
?? android/app/src/main/java/com/snitunnel/app/SharingMethods.java
?? android/app/src/main/java/com/snitunnel/app/Theme.java
?? android/app/src/main/java/com/snitunnel/app/TunnelOptions.java
?? android/app/src/main/java/com/snitunnel/app/UsageStore.java
?? android/app/src/main/res/drawable/ic_check.xml
?? android/app/src/main/res/drawable/ic_chevron.xml
?? android/app/src/main/res/drawable/ic_nav_configs.xml
?? android/app/src/main/res/drawable/ic_nav_connection.xml
?? android/app/src/main/res/drawable/ic_nav_settings.xml
?? android/app/src/main/res/drawable/ic_nav_usage.xml
?? android/app/src/test/java/com/snitunnel/app/AdvancedConfigTest.java
?? android/release-notes-1.1.0.md

Diff stat (tracked):
 android/README.md                                  |   13 +-
 android/TEST_RESULTS.md                            |   16 +
 android/app/build.gradle                           |    5 +-
 android/app/src/main/AndroidManifest.xml           |    6 +
 .../main/java/com/snitunnel/app/AppSettings.java   |  185 ++-
 .../main/java/com/snitunnel/app/MainActivity.java  | 1259 +++++++++++++++++---
 .../src/main/java/com/snitunnel/app/Profile.java   |   76 +-
 .../main/java/com/snitunnel/app/TunnelService.java |  207 +++-
 packaging/linux/network.py                         |   52 +-
 src/stats.rs                                       |   46 +-
 10 files changed, 1608 insertions(+), 257 deletions(-)


### Snapshot 2026-12-22T04:18:05+02:00

Changed files:
 M packaging/linux/network.py
 M src/stats.rs
?? android/ANDROID_UI_PROGRESS.md

Diff stat (tracked):
 packaging/linux/network.py | 52 ++++++++++++++++++++++++++++++++++------------
 src/stats.rs               | 46 +++++++++++++++++++++++++++++++++++++++-
 2 files changed, 84 insertions(+), 14 deletions(-)

