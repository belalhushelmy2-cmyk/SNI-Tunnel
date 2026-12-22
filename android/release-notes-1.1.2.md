# SNI Tunnel for Android 1.1.2

Polish and correctness update for the phone app.

## Fixed
- **Toggles now visibly switch and save.** Tapping a row or its switch runs the
  real action and rebuilds the row, so the switch always shows the stored state.
- **Duplicate servers.** Importing a server that already exists no longer adds a
  second copy; the import reports how many duplicates it skipped. Configs shows
  a "Remove N duplicate server(s)" action for entries saved by earlier builds.
  Pressing Use only selects a server and never creates one.
- **Ping is visible.** Each server row probes TCP reachability automatically
  (at most four at a time) and shows "Ping: N ms", "measuring…" or
  "unreachable". The Connection screen shows TCP ping for the selected server
  and HTTPS latency once connected.
- **Clear connection state.** The Connection card now shows a colored
  ● Connected / ● Connecting… / ● Disconnected chip, and a LAST EVENT card
  with the exact redacted error instead of only a generic hint.

## Notes
The server in the reported failure (`fr5.taskflowhub.org:2087`, SNI `ea.com`)
answers a valid TLS handshake from a desktop network, so the remaining
connection error is surfaced verbatim by LAST EVENT for diagnosis; it is not
silently hidden. Xray core binary is unchanged.

## Validation
40+ JVM tests per flavor pass, now including Robolectric launch tests, a toggle
state regression test and duplicate-detection tests. Generated Xray configs are
validated with the pinned core (`xray run -test`). No physical device was
available in this environment. versionCode 10.
