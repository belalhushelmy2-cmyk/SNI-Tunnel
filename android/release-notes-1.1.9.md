# SNI Tunnel for Android 1.1.9

DNS reliability fix.

## Fixed
- **Removed the DoT DNS option.** The bundled core has no DNS-over-TLS
  client, so "DoT" sent plain DNS over TCP to port 853 (a TLS-only port) and
  every lookup hung. That made thumbnails stay blank, downloads stall and
  Play Store installs never finish while other traffic kept working.
  A saved DoT preference now falls back to DoH automatically.
- If the phone's system Private DNS is set to a strict host, Android itself
  sends all DNS over TLS on port 853. Set Android Settings -> Network ->
  Private DNS to "Automatic" for the tunnel to manage DNS.

## Transport guidance
- DoH is the most compatible remote DNS through this tunnel.
- DoQ works with the pinned core.
- UDP depends on the server relaying UDP; if it does not, the app falls
  back to DoH.

## Validation
- All Android unit tests pass on both phone and TV flavors.
