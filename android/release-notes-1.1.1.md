# SNI Tunnel for Android 1.1.1

Fixes the 1.1.0 launch crash. The app no longer stops immediately when opened:
the phone navigation bar was built before the theme was resolved.

## Validation
- Added a real Robolectric launch test that starts `MainActivity` and opens the
  Settings screen for both flavors, so a launch regression fails the test suite.
- `testPhoneDebugUnitTest`, `testTvDebugUnitTest`, lint and signed release
  assembly pass. No physical device was available in this environment.

Xray core binary, tunnel behavior and the desktop app are unchanged.
versionCode 9 (1.1.0 was 8).
