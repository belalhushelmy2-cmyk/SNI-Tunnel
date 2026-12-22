# SNI Tunnel for Android 1.1.8

DNS + media-CDN fixes.

## Fixed
- **Apps could still fail to load thumbnails/downloads when DoT or DoQ DNS was selected.** The tunnel does not reliably carry DNS-over-TLS (port 853) or DNS-over-QUIC, so A-record lookups timed out and new connections (video thumbnails, browser downloads) failed while old/cached ones kept working. The app now detects a failed DNS check and automatically falls back to DNS-over-HTTPS, which works through the tunnel, and saves that choice so reconnects use it.
- **Ad blocker blocked media CDN domains.** The ad/tracker list included `facebook.net` and `fbcdn.net`, which serve photos and video thumbnails, not just ads. With the blocker on, media on Facebook/Instagram and similar platforms failed to load. These domains were removed from the block list.
- **UDP DNS now stays inside the tunnel.** Remote UDP DNS is routed through the proxy instead of a direct rule, so it no longer leaks outside the VPN.

## Validation
- All Android unit tests pass on both phone and TV flavors; lint passes.
- Generated configs verified against the pinned Xray core (`xray run -test`).
- DNS/HTTPS/20 MB download validated end-to-end against the real server profile through the built configs.
- No Xray core change.
