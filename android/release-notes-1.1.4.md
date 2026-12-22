# SNI Tunnel for Android 1.1.4

Duplicate-card fix.

## Fixed
- **Every copy of a server looked SELECTED.** Older imports could reuse the
  same local id, so selection matched all of them and pressing any button
  appeared to duplicate the config. On load, shared ids are now repaired:
  the first entry keeps the id (and the selection) and the others receive new
  ids, saved once.
- Blank server names now fall back to the server address instead of an empty
  title.
- The "Remove N duplicate server(s)" action is shown above the server list so
  it is visible without scrolling.

## Validation
48 JVM tests per flavor pass, covering id repair (first kept, others unique),
the name fallback, duplicate detection, toggles, Robolectric launch and the
generated Xray configs. No physical device was available. versionCode 12.
No Xray core change.
