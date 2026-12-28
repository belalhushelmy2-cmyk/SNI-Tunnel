## 2.2.4 - connection lifecycle

Connect now always starts from a clean slate, stalled attempts are stopped
instead of spinning forever, and disconnect steps are bounded and reported.
See [release notes](RELEASE_NOTES.md).

## 2.2.3 — bounded TUN connection tracking

The tracked-connection set behind the TUN connection count is capped at 4096
entries with FIFO eviction, so a long session can no longer grow memory without
limit when core log lines are missed. See [release notes](RELEASE_NOTES.md).

## 2.2.2 — Linux TUN certificate pins

Linux TUN mode no longer aborts with “NetMod 1.6.1 cannot preserve an explicit
certificate pin” when a repaired link carries a certificate pin. See
[release notes](RELEASE_NOTES.md).

## 2.2.1 — TUN mode DNS repair

TUN mode now resolves a blocked server name through DNS-over-HTTPS before
tunnel setup. See [release notes](RELEASE_NOTES.md).

## 2.2.0 — import a link, connect, no editing

VMess, VLESS and VLESS REALITY links can be used exactly as they were
received. Blocked server names fall back to DNS-over-HTTPS, a certificate that
does not match the link's SNI is pinned for the session, and flaky endpoints
are multiplexed. Repairs are logged and are never saved into the profile.
See [release notes](RELEASE_NOTES.md) and [validation](TEST_RESULTS.md).

## 2.1.6 — per-app traffic usage

Linux desktop: open **App usage → Start monitoring** for measured per-app TCP
download/upload totals and live speeds. Includes direct and tunneled TCP; UDP/QUIC
and connections between samples are omitted. See [release notes](RELEASE_NOTES.md).

## Android phone and Android TV

Native Android 1.0.6 phone/TV apps are available in the [Android project](android/README.md).
Both require Android 10+ and 64-bit ARM/x86_64 userspace. They bundle Xray and
use Android's VPN permission flow. TV adds a Leanback launcher and D-pad controls.
See [Android validation](android/TEST_RESULTS.md) and its documented limits.
Desktop and Android versions, package IDs and user stores are separate.

## Install or update on Linux

Desktop release 2.1.5 includes the measured proxy performance controls and a
premium dark desktop interface with a connection-health dashboard and real traffic history. The command
below updates an existing installation to the latest published package.

```bash
curl -fsSL https://raw.githubusercontent.com/belalhushelmy2-cmyk/SNI-Tunnel/main/install.sh -o "$HOME/sni-tunnel-install.sh" && bash "$HOME/sni-tunnel-install.sh"
```

Run without sudo; dependency installation requests it when needed. Launch with
`~/.local/bin/sni-tunnel-v2`; update with `~/.local/bin/sni-tunnel-v2 update`.
Supports Linux x86_64/glibc >=2.30 with dependency mappings for apt, pacman, dnf,
zypper and xbps. See [terminal installation](INSTALL.md) for prerequisites,
other distributions, checks and removal.

## 2.1.1 desktop release

Choose the **Arch/Omarchy** or **Ubuntu 24.04** `offline.bin` installer for bundled runtime dependencies. Run it as your normal desktop user; it requests administrator authorization for installation. Both offline bundles also include the AppImage and portable files. Native Arch `-bin`, DEB, AppImage, portable Linux tar, Windows installer and Windows portable ZIP are also produced. See [offline packaging](packaging/offline/README.md) for prerequisites and build details. Android is not included.

# SNI Tunnel V2

A Rust + Slint desktop client for Windows and Linux using Xray-core, with
independent VMess credentials, TLS SNI, WebSocket Host/path and dial address.
The Linux client now uses the native Slint interface.

[Latest release](https://github.com/belalhushelmy2-cmyk/SNI-Tunnel/releases/latest)
· [Validation](TEST_RESULTS.md) · [Migration and rollback](MIGRATION.md)

## Downloads and launch

| Platform | Artifact | Launch |
| --- | --- | --- |
| Windows 10/11 x64 | `SNI-Tunnel-V2-Setup-x64.exe` (or `SNI-Tunnel-V2-3.0.0-windows-x64-portable.zip`) | Install, then open SNI Tunnel V2 |
| Linux x86_64 | `SNI-Tunnel-V2-3.0.0-x86_64.AppImage` | Mark executable and open |
| Debian-family amd64 | `sni-tunnel-v2_3.0.0_amd64.deb` | Install using the package manager |
| Fedora/RHEL x86_64 | `sni-tunnel-v2-3.0.0-1.x86_64.rpm` | Install using the package manager |
| Portable Linux | `sni-tunnel-v2_3.0.0_amd64.tar.gz` | Extract and run `start.sh` |
| Arch x86_64 | `sni-tunnel-v2-bin-3.0.0-1-x86_64.pkg.tar.zst` or `SNI-Tunnel-V2-3.0.0-arch-x86_64-offline.bin` | Install with pacman or run the offline installer |
| Ubuntu 24.04 x86_64 | `SNI-Tunnel-V2-3.0.0-ubuntu-24.04-x86_64-offline.bin` | Run the offline installer as your desktop user |
| macOS arm64 / x86_64 | `SNI-Tunnel-V2-3.0.0-macos-arm64.dmg` / `SNI-Tunnel-V2-3.0.0-macos-x86_64.dmg` | Open the DMG and launch SNI Tunnel |
| FreeBSD amd64 | `sni-tunnel-v2-3.0.0.pkg` | Install with `pkg install` |

Verify downloads against the release's `SHA256SUMS`. The installers include their
Xray/helper runtime assets; Rust and Cargo are build tools, not user requirements.
Linux requires glibc >=2.30, Python 3.8+, fontconfig and X11/Wayland desktop
libraries. TUN also requires host PolicyKit, iproute2, kmod and a usable TUN device.
See [AppImage details](packaging/linux/APPIMAGE.md), including its FUSE-free fallback.

## Interface and connection behavior

- Dark sidebar, first-click navigation, centered menu rows and a scrolling dashboard.
- Actual traffic counters/history, session duration, active server/SNI and measured IP.
- Server search/sorting, clipboard and VMess import/export, duplication and testing.
- Imports always append profiles with fresh IDs and distinct names; existing profiles are kept.
- Live server TCP latency every three seconds (two-second timeout), with honest unavailable readings. This measures TCP setup, not tunnel/HTTP health.
- Native Linux StatusNotifierItem tray for Wayland/X11 desktops that provide a tray host. Close-to-tray, show, connect, disconnect, test and quit are supported; a missing host keeps the window accessible.
- Scrollable editor, UUID visibility, validation and unsaved-change confirmation.
- Searchable/redacted logs with copy/export and simple/advanced views.
- Bounded recovery, explicit degraded/error states and cleanup of owned resources.

A successful connection state requires forwarding checks. CPU/RAM observations
and the exact test scope are in [TEST_RESULTS.md](TEST_RESULTS.md). The first V2
release still has unexecuted Windows networking, target-distribution installation,
and Wi-Fi/suspend recovery checks; a successful build does not cover those cases.

Linux defaults to 100% UI scale. Set `SLINT_SCALE_FACTOR` explicitly to override it.
Its system-proxy adapter supports GNOME/Cinnamon-compatible gsettings desktops.
Other desktops can use the local HTTP/SOCKS listeners manually or use TUN. Windows compatibility options remain specific to Windows; Linux uses its native
tray integration and nftables-based protection.
The preserved Linux Xray 1.6.1/BadVPN path supports VMess WebSocket + TLS and rejects
unsupported XUDP/certificate-pin combinations rather than discarding settings.

## Per-app traffic usage (Linux desktop)

Open **App usage → Start monitoring** to see visible applications ranked by
observed TCP usage, with download/upload totals, live rates and open connection
counts. Pause retains totals and excludes traffic during the pause; Reset clears
the in-memory history. Nothing is saved or sent anywhere.

These are **device TCP measurements**, including direct connections and connections
through TUN or the local proxy. They are separate from the Overview's tunnel
totals. UDP/QUIC, processes hidden by operating-system permissions, and connections
that open and close between one-second samples are not included. Local IPC and
the tunnel's relay processes are excluded to avoid counting those copies again.
No administrator access is requested. Linux needs `ss` from iproute2 (Fedora:
iproute), already included in the Linux package dependencies. Other desktop
platforms show an explicit unavailable state rather than estimated usage.

The collector reads the kernel's TCP counters and socket ownership through
[`ss`](https://man7.org/linux/man-pages/man8/ss.8.html), using socket cookies to
track connections and grouping processes by executable name. At most 512 app
groups and 20,000 simultaneous sockets are tracked; restarting the app clears the
session. It cannot prove which individual connections traversed the VPN.

## Saved profiles

V2 uses separate user data:

- Windows: `%LOCALAPPDATA%\SniTunnelV2`
- Linux: `$XDG_DATA_HOME/sni-tunnel-v2`, normally `~/.local/share/sni-tunnel-v2`

Migration requires an empty V2 store, keeps permanent original-byte backups and
verifies saved/reloaded profiles. Run it as the owner of the original profiles;
Windows DPAPI data must stay with the same Windows account. Example for the
previous Linux Tk store:

```sh
./SNI-Tunnel-V2-3.0.0-x86_64.AppImage migrate "$HOME/.config/sni-tunnel-linux"
```

Disconnect the previous tunnel first. Do not run old/new clients against the same
TUN adapter. Original profiles and release artifacts remain available for rollback.
See [MIGRATION.md](MIGRATION.md); the app does not automatically uninstall old clients.

## Build from source

Use the pinned lockfile. Linux GUI build dependencies include a C compiler,
fontconfig development files, CMake, Python and standard desktop development libs.

```sh
cargo test --all --locked
cargo build --release --locked
```

For the portable glibc-2.30 build, install Zig 0.17.0 and cargo-zigbuild 0.24.0,
then run:

```sh
./packaging/linux/build-portable.sh
python3 packaging/linux/appimage.py
```

Third-party source/runtime archives are restored and hash-verified automatically
from the retained v0.4.3 source asset. They are included in complete release source
ZIPs; `python3 packaging/linux/fetch-vendor.py` restores them in a Git checkout.
No development caches, private profiles, keys or runtime logs are packaged.

Windows uses the Rust GNU toolchain, w64devkit resources/import libraries, 7-Zip
and NSIS. `packaging/windows/build.ps1` builds the installer. The Actions workflow
contains the pinned clean-runner setup; the inherited Windows notes in AGENTS.md
explain the self-contained linker and compiler stack requirements.

GitHub Actions builds and tests Linux, Windows, Arch, Fedora, macOS and FreeBSD
packages from one source commit. Publishing is requested by a main commit
containing `[publish-release]`, or by the workflow's explicit publish input.
Assets upload to a draft first; the workflow marks the release Latest only after
all platform builds and uploads succeed. Published version tags are preserved.
Android APKs are not part of the v3.0.0 desktop release; Android is built and
versioned separately.

## Performance controls and measurements

Settings → Local proxy performance offers Balanced (the conservative default),
Low Latency (TCP_NODELAY), and Maximum Throughput (TCP_NODELAY plus 64 KiB
relay buffers per direction). These apply on the next proxy session; they never
change saved server credentials, `ea.com` SNI, TLS verification, MUX, DNS or MTU.
The selector is disabled in TUN mode because that datapath bypasses this relay.

See [PERFORMANCE_BASELINE.md](PERFORMANCE_BASELINE.md) and
[PERFORMANCE_RESULTS.md](PERFORMANCE_RESULTS.md). The benchmark is local-only:

```sh
python3 scripts/benchmark-proxy.py --baseline-ref ef7a36e344d2be62b48f52c4ced710df3a1eeccb
```

It compiles the checkpoint's original proxy code into a temporary benchmark
adapter and compares it with the current relay using identical loopback
workloads. No real profiles, external downloads or system routing changes are used.
Local benchmark throughput must not be interpreted as Internet speed. Low Latency can reduce bulk download throughput; use Balanced for conservative behavior or Maximum Throughput for large transfers.

Cloudflare WARP on a provider's server requires its administrator. A VMess link
alone cannot install or reconfigure that server. Client-side WARP chaining is
[a separate Xray capability](https://xtls.github.io/en/document/level-2/warp.html)
requiring a registered WARP/WireGuard profile and a compatible core. This
performance change preserves the existing Linux 1.6.1 core, and does not add a
nonfunctional WARP toggle or register an external account.

Fedora x86_64 native RPM installation: [Fedora install instructions](INSTALL.md#fedora-native-rpm).

Solus and AerynOS native installation: [distro packages and updates](INSTALL.md#solus-native-package).
Native macOS/FreeBSD proxy previews: [support scope and build instructions](packaging/native/README.md).
