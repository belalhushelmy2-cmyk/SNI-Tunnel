# SNI Tunnel for Android 1.1.5

Motion and clarity update for the phone interface.

## New
- Screens fade and slide in when you navigate; re-renders (like a toggle)
  do not re-animate.
- Touch ripples on buttons, rows and option cards.
- The Connect area shows an indeterminate progress bar and a pulsing
  ● Connecting… chip while a connection is being established.
- The Connect button reads Connect / Connecting… / Disconnect to match the
  real tunnel state, and the Connection tab icon turns amber while connecting
  and green when verified.
- Bottom-bar icons pop slightly when selected.
- The 30-day usage chart grows in when opened.

## More intuitive
- A selected server's action reads "Selected ✓" instead of a repeated Use.
- The duplicate-cleanup action is above the list.
- Every toggle reflects its stored value immediately (regression tested).

## Validation
50 JVM tests per flavor pass, including Robolectric launch, toggle, connect
state, usage chart, duplicate and id-repair tests, plus generated Xray config
validation. No physical device was available. versionCode 13.
No Xray core change.
