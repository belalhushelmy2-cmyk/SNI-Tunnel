package com.snitunnel.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Set;

/** Immutable snapshot of the settings that affect a single connection attempt.
     * The active copy may switch its DNS transport automatically if the selected
     * one does not work through the tunnel. */
final class TunnelOptions {
    final String mode, autoSelect, dnsServer, dnsBootstrap, perAppMode, shareMethod;
    String dnsType; // active transport; may fall back from DoT/DoQ/UDP to DoH
    boolean tlsFragment; // session-only: an automatic TLS repair may enable it without saving it
    final boolean adBlock, blockQuic, gaming, doubleVpn, ipv6, bypassPrivate;
    final boolean allowUpstream, shareVpnHotspot, proxyAuth, shareLan;
    final String exitProfileId, proxyUser, proxyPassword;
    final int proxyPort;
    final Set<String> allowedApps, disallowedApps;

    /** Exit node config, injected by the service after looking up the selected profile. */
    JSONObject exitProfile;
    /** Set from AppSettings so the service can register screen on/off handling. */
    boolean batterySaver;

    TunnelOptions(String mode, String autoSelect, boolean tlsFragment, boolean adBlock,
                  boolean blockQuic, boolean gaming, boolean doubleVpn, String exitProfileId,
                  String dnsType, String dnsServer, String dnsBootstrap, String perAppMode,
                  Set<String> allowedApps, Set<String> disallowedApps, boolean ipv6,
                  boolean bypassPrivate, boolean allowUpstream, boolean shareVpnHotspot,
                  int proxyPort, String shareMethod, boolean proxyAuth, String proxyUser,
                  String proxyPassword, boolean shareLan) {
        this.mode = mode;
        this.autoSelect = autoSelect;
        this.tlsFragment = tlsFragment;
        this.adBlock = adBlock;
        this.blockQuic = blockQuic;
        this.gaming = gaming;
        this.doubleVpn = doubleVpn;
        this.exitProfileId = exitProfileId;
        this.dnsType = dnsType;
        this.dnsServer = dnsServer;
        this.dnsBootstrap = dnsBootstrap;
        this.perAppMode = perAppMode;
        this.allowedApps = allowedApps;
        this.disallowedApps = disallowedApps;
        this.ipv6 = ipv6;
        this.bypassPrivate = bypassPrivate;
        this.allowUpstream = allowUpstream;
        this.shareVpnHotspot = shareVpnHotspot;
        this.proxyPort = proxyPort;
        this.shareMethod = shareMethod;
        this.proxyAuth = proxyAuth;
        this.proxyUser = proxyUser;
        this.proxyPassword = proxyPassword;
        this.shareLan = shareLan;
    }

    /** Legacy shape used by config(port) and existing tests: plain DNS-over-TCP. */
    static TunnelOptions legacy() {
        TunnelOptions options = defaults();
        return new TunnelOptions(options.mode, options.autoSelect, false, false, false, false,
                false, "", "tcp", options.dnsServer, options.dnsBootstrap, options.perAppMode,
                options.allowedApps, options.disallowedApps, true, options.bypassPrivate,
                options.allowUpstream, options.shareVpnHotspot, options.proxyPort, options.shareMethod,
                options.proxyAuth, options.proxyUser, options.proxyPassword, options.shareLan);
    }

    static TunnelOptions defaults() {
        return new TunnelOptions(AppSettings.MODE_VPN, AppSettings.AUTO_OFF,
                false, false, false, false, false, "",
                AppSettings.DNS_DOH, "1.1.1.1", "1.1.1.1", AppSettings.ROUTING_ALL,
                new java.util.LinkedHashSet<>(), new java.util.LinkedHashSet<>(),
                false, true, false, true, 8181, AppSettings.SHARE_PROXY,
                false, "sni", "", false);
    }

    boolean isProxyOnly() { return AppSettings.MODE_PROXY.equals(mode); }

    /** Switch the active copy to another DNS transport (automatic fallback). */
    void useDns(String type) { this.dnsType = type; }

    /** Xray inbound authentication object for the LAN/shared proxy (noauth when off). */
    JSONObject inboundAuth() throws Exception {
        JSONObject auth = new JSONObject().put("udp", true);
        if (proxyAuth) {
            JSONArray users = new JSONArray().put(new JSONObject()
                    .put("user", proxyUser).put("pass", proxyPassword));
            auth.put("auth", "password").put("accounts", users);
        } else {
            auth.put("auth", "noauth");
        }
        return auth;
    }

    /** Public IPv4 destinations to route when private networks are bypassed. */
    static String[] publicRoutes() {
        return new String[]{
                "1.0.0.0", "8", "2.0.0.0", "7", "4.0.0.0", "6", "8.0.0.0", "7",
                "11.0.0.0", "8", "12.0.0.0", "6",
                "16.0.0.0", "4", "32.0.0.0", "3", "64.0.0.0", "3",
                "96.0.0.0", "4", "112.0.0.0", "5", "120.0.0.0", "6",
                "124.0.0.0", "7", "126.0.0.0", "8",
                "128.0.0.0", "3", "160.0.0.0", "5", "168.0.0.0", "8", "170.0.0.0", "7",
                "172.0.0.0", "12", "172.32.0.0", "11", "173.0.0.0", "8",
                "174.0.0.0", "7", "176.0.0.0", "4", "192.0.0.0", "10",
                "192.64.0.0", "11", "192.128.0.0", "11", "192.160.0.0", "13",
                "192.169.0.0", "16", "192.170.0.0", "15", "192.172.0.0", "14",
                "192.176.0.0", "12", "192.192.0.0", "10", "193.0.0.0", "8",
                "194.0.0.0", "7", "196.0.0.0", "6", "200.0.0.0", "5",
                "208.0.0.0", "4"
        };
    }

    /** A deliberately small, high-signal ad/tracker domain set for routing-level blocking. */
    static String[] adDomains() {
        return new String[]{
                "doubleclick.net", "googlesyndication.com", "googleadservices.com",
                "adservice.google.com", "admob.com", "adnxs.com", "amazon-adsystem.com",
                "scorecardresearch.com", "quantserve.com",
                "taboola.com", "outbrain.com", "criteo.com", "pubmatic.com",
                "rubiconproject.com", "openx.net", "adcolony.com", "adsafeprotected.com",
                "moatads.com", "doubleverify.com", "adsrvr.org", "adtruth.com"
        };
    }
}
