package com.snitunnel.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** All persistent user preferences. Defaults match the shipped phone defaults. */
final class AppSettings {
    static final String MODE_VPN="vpn", MODE_PROXY="proxy";
    static final String AUTO_OFF="off", AUTO_ALL="all", AUTO_FAVORITES="favorites";
    static final String DNS_DOH="doh", DNS_DOT="dot", DNS_DOQ="doq", DNS_UDP="udp";
    static final String ROUTING_ALL="all", ROUTING_ALLOWED="allowed", ROUTING_DISALLOWED="disallowed";
    static final String SHARE_PROXY="proxy", SHARE_ROOT="root", SHARE_SHIZUKU="shizuku";
    static final String THEME_SYSTEM="system", THEME_LIGHT="light", THEME_DARK="dark";

    final SharedPreferences prefs;

    AppSettings(Context context) {
        prefs = context.getSharedPreferences("settings", 0);
    }

    // --- existing health/recovery preferences ---------------------------------
    int interval() { return Math.max(15, Math.min(3600, prefs.getInt("interval", 60))); }
    int timeout() { return Math.max(3, Math.min(30, prefs.getInt("timeout", 10))); }
    boolean health() { return prefs.getBoolean("health", true); }
    boolean reconnect() { return prefs.getBoolean("reconnect", true); }
    JSONArray sniProfiles() {
        try { return new JSONArray(prefs.getString("sniProfiles", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    void saveSni(JSONArray list) throws Exception {
        if (!prefs.edit().putString("sniProfiles", list.toString()).commit())
            throw new Exception("Could not save SNI profiles");
    }
    Profile apply(Profile server) throws Exception {
        Profile result = new Profile(server.value);
        String selected = prefs.getString("selectedSni", "");
        JSONArray list = sniProfiles();
        for (int n = 0; n < list.length(); n++) {
            JSONObject p = list.getJSONObject(n);
            if (p.optString("id").equals(selected)) {
                result.value.put("sni", p.getString("sni"));
                break;
            }
        }
        String override = globalSniHost();
        if (globalSniOverride() && !override.isEmpty()) {
            result.value.put("sni", override);
            result.value.put("host", override);
        }
        return result;
    }

    // --- connection -----------------------------------------------------------
    String connectionMode() { return pick("mode", MODE_VPN, MODE_VPN, MODE_PROXY); }
    void connectionMode(String v) { put("mode", v); }
    String autoSelect() { return pick("autoSelect", AUTO_OFF, AUTO_OFF, AUTO_ALL, AUTO_FAVORITES); }
    void autoSelect(String v) { put("autoSelect", v); }
    boolean hotspotConnect() { return prefs.getBoolean("hotspotConnect", true); }
    void hotspotConnect(boolean v) { put("hotspotConnect", v); }
    boolean speedNotification() { return prefs.getBoolean("speedNotification", true); }
    void speedNotification(boolean v) { put("speedNotification", v); }

    // --- anti-censorship ------------------------------------------------------
    boolean tlsFragment() { return prefs.getBoolean("tlsFragment", false); }
    void tlsFragment(boolean v) { put("tlsFragment", v); }
    boolean globalSniOverride() { return prefs.getBoolean("globalSniOverride", false); }
    void globalSniOverride(boolean v) { put("globalSniOverride", v); }
    String globalSniHost() { return prefs.getString("globalSniHost", ""); }
    void globalSniHost(String v) { put("globalSniHost", v.trim()); }

    // --- advanced modes -------------------------------------------------------
    boolean adBlock() { return prefs.getBoolean("adBlock", false); }
    void adBlock(boolean v) { put("adBlock", v); }
    boolean blockQuic() { return prefs.getBoolean("blockQuic", false); }
    void blockQuic(boolean v) { put("blockQuic", v); }
    boolean gaming() { return prefs.getBoolean("gaming", false); }
    void gaming(boolean v) { put("gaming", v); }
    boolean doubleVpn() { return prefs.getBoolean("doubleVpn", false); }
    void doubleVpn(boolean v) { put("doubleVpn", v); }
    String exitProfileId() { return prefs.getString("exitProfileId", ""); }
    void exitProfileId(String v) { put("exitProfileId", v); }
    boolean batterySaver() { return prefs.getBoolean("batterySaver", false); }
    void batterySaver(boolean v) { put("batterySaver", v); }

    // --- DNS ------------------------------------------------------------------
    String dnsType() { return pick("dnsType", DNS_DOH, DNS_DOH, DNS_DOT, DNS_DOQ, DNS_UDP); }
    void dnsType(String v) { put("dnsType", v); }
    String dnsServer() {
        String value = prefs.getString("dnsServer", "1.1.1.1").trim();
        return value.isEmpty() ? "1.1.1.1" : value;
    }
    void dnsServer(String v) { put("dnsServer", v.trim()); }
    String dnsBootstrap() {
        String value = prefs.getString("dnsBootstrap", "1.1.1.1").trim();
        return value.isEmpty() ? "1.1.1.1" : value;
    }
    void dnsBootstrap(String v) { put("dnsBootstrap", v.trim()); }

    // --- routing --------------------------------------------------------------
    String perAppMode() { return pick("perAppMode", ROUTING_ALL, ROUTING_ALL, ROUTING_ALLOWED, ROUTING_DISALLOWED); }
    void perAppMode(String v) { put("perAppMode", v); }
    Set<String> appList(boolean allowed) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(allowed ? "allowedApps" : "disallowedApps", "[]"));
            for (int n = 0; n < array.length(); n++) result.add(array.getString(n));
        } catch (Exception ignored) { }
        return result;
    }
    void appList(boolean allowed, Set<String> packages) {
        JSONArray array = new JSONArray();
        for (String value : packages) array.put(value);
        put(allowed ? "allowedApps" : "disallowedApps", array.toString());
    }
    boolean ipv6() { return prefs.getBoolean("ipv6", false); }
    void ipv6(boolean v) { put("ipv6", v); }
    boolean bypassPrivate() { return prefs.getBoolean("bypassPrivate", true); }
    void bypassPrivate(boolean v) { put("bypassPrivate", v); }
    boolean allowUpstream() { return prefs.getBoolean("allowUpstream", false); }
    void allowUpstream(boolean v) { put("allowUpstream", v); }

    // --- hotspot sharing ------------------------------------------------------
    boolean shareVpnHotspot() { return prefs.getBoolean("shareVpnHotspot", true); }
    void shareVpnHotspot(boolean v) { put("shareVpnHotspot", v); }
    int proxyPort() {
        int value = prefs.getInt("proxyPort", 8181);
        return value >= 1024 && value <= 65535 ? value : 8181;
    }
    void proxyPort(int v) { put("proxyPort", v); }
    String shareMethod() { return pick("shareMethod", SHARE_PROXY, SHARE_PROXY, SHARE_ROOT, SHARE_SHIZUKU); }
    void shareMethod(String v) { put("shareMethod", v); }
    boolean proxyAuth() { return prefs.getBoolean("proxyAuth", false); }
    void proxyAuth(boolean v) { put("proxyAuth", v); }
    String proxyUser() { return prefs.getString("proxyUser", "sni"); }
    void proxyUser(String v) { put("proxyUser", v.trim()); }
    String proxyPassword() { return prefs.getString("proxyPassword", ""); }
    void proxyPassword(String v) { put("proxyPassword", v); }
    boolean shareLan() { return prefs.getBoolean("shareLan", false); }
    void shareLan(boolean v) { put("shareLan", v); }

    // --- appearance -----------------------------------------------------------
    String theme() { return pick("theme", THEME_DARK, THEME_SYSTEM, THEME_LIGHT, THEME_DARK); }
    void theme(String v) { put("theme", v); }
    String palette() { return pick("palette", "SNI", "SNI", "Aurora", "Ember", "Graphite", "Orchid", "Paper", "Matcha"); }
    void palette(String v) { put("palette", v); }
    boolean showSuggestions() { return prefs.getBoolean("showSuggestions", true); }
    void showSuggestions(boolean v) { put("showSuggestions", v); }
    boolean usageInBottomBar() { return prefs.getBoolean("usageInBottomBar", true); }
    void usageInBottomBar(boolean v) { put("usageInBottomBar", v); }
    String language() { return "System default"; }

    // --- identity -------------------------------------------------------------
    String deviceId() {
        String value = prefs.getString("deviceId", "");
        if (value.isEmpty()) {
            value = UUID.randomUUID().toString();
            put("deviceId", value);
        }
        return value;
    }

    /** Snapshot consumed by the tunnel and the Xray config builder. */
    TunnelOptions tunnelOptions() {
        TunnelOptions result = new TunnelOptions(
                connectionMode(), autoSelect(), tlsFragment(), adBlock(), blockQuic(), gaming(),
                doubleVpn(), exitProfileId(), dnsType(), dnsServer(), dnsBootstrap(),
                perAppMode(), appList(true), appList(false), ipv6(), bypassPrivate(), allowUpstream(),
                shareVpnHotspot(), proxyPort(), shareMethod(), proxyAuth(), proxyUser(), proxyPassword(), shareLan());
        result.batterySaver = batterySaver();
        return result;
    }

    private String pick(String key, String fallback, String... allowed) {
        String value = prefs.getString(key, fallback);
        for (String candidate : allowed) if (candidate.equals(value)) return value;
        return fallback;
    }
    private void put(String key, String value) { prefs.edit().putString(key, value).apply(); }
    private void put(String key, boolean value) { prefs.edit().putBoolean(key, value).apply(); }
    private void put(String key, int value) { prefs.edit().putInt(key, value).apply(); }
}
