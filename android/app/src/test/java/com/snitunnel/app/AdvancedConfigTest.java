package com.snitunnel.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;

import static org.junit.Assert.*;

/** Verifies every new Xray config option and, when a binary is supplied, validates with Xray itself. */
public class AdvancedConfigTest {
    private static JSONObject server() throws Exception {
        return new JSONObject()
                .put("add", "dial.example").put("port", 443)
                .put("id", "00000000-0000-4000-8000-000000000104")
                .put("net", "ws").put("path", "/socket")
                .put("tls", "tls").put("sni", "ea.com").put("host", "ws.example");
    }
    private static TunnelOptions options(String dnsType) {
        TunnelOptions o = new TunnelOptions(AppSettings.MODE_VPN, AppSettings.AUTO_OFF,
                true, true, true, true, true, "exit-id", dnsType, "1.1.1.1", "1.1.1.1",
                AppSettings.ROUTING_ALL, new LinkedHashSet<>(), new LinkedHashSet<>(),
                true, true, true, true, 8181, AppSettings.SHARE_PROXY,
                true, "user", "pass", true);
        o.batterySaver = true;
        try { o.exitProfile = server(); } catch (Exception e) { throw new RuntimeException(e); }
        return o;
    }
    private static JSONObject findOutbound(JSONObject config, String tag) throws Exception {
        JSONArray outbounds = config.getJSONArray("outbounds");
        for (int n = 0; n < outbounds.length(); n++) {
            JSONObject outbound = outbounds.getJSONObject(n);
            if (tag.equals(outbound.optString("tag"))) return outbound;
        }
        throw new AssertionError("Missing outbound " + tag);
    }
    private static boolean hasRule(JSONObject config, String key, String value) throws Exception {
        JSONArray rules = config.getJSONObject("routing").getJSONArray("rules");
        for (int n = 0; n < rules.length(); n++) if (value.equals(rules.getJSONObject(n).optString(key))) return true;
        return false;
    }

    @Test public void allAdvancedOptionsProduceExpectedConfig() throws Exception {
        JSONObject config = new Profile(server()).config(1080, options(AppSettings.DNS_DOH));
        JSONObject stream = findOutbound(config, "proxy").getJSONObject("streamSettings");
        assertEquals("fragment", stream.getJSONObject("finalmask").getJSONArray("tcp").getJSONObject(0).getString("type"));
        assertEquals("tlshello", stream.getJSONObject("finalmask").getJSONArray("tcp").getJSONObject(0)
                .getJSONObject("settings").getString("packets"));
        assertTrue(stream.getJSONObject("sockopt").getBoolean("tcpFastOpen"));
        assertEquals("exit", stream.getJSONObject("sockopt").getString("dialerProxy"));
        assertEquals("vmess", findOutbound(config, "exit").getString("protocol"));
        assertEquals("blackhole", findOutbound(config, "block").getString("protocol"));
        assertTrue(hasRule(config, "outboundTag", "block"));
        assertTrue(config.getJSONArray("inbounds").length() >= 2);
        JSONObject shared = config.getJSONArray("inbounds").getJSONObject(1);
        assertEquals("mixed", shared.getString("protocol"));
        assertEquals("0.0.0.0", shared.getString("listen"));
        assertEquals(8181, shared.getInt("port"));
        assertEquals("password", shared.getJSONObject("settings").getString("auth"));
        assertEquals("https://1.1.1.1/dns-query", config.getJSONObject("dns").getJSONArray("servers").getString(0));
        assertFalse(config.toString().contains("freedom"));
        assertFalse(config.toString().contains("tlsFragment"));
        assertFalse(config.toString().contains("\"allowInsecure\":true"));
    }

    @Test public void dnsModesSelectCorrectTransport() throws Exception {
        JSONObject direct = new Profile(server()).config(1080, options("tcp"));
        assertEquals("tcp", findOutbound(direct, "dns-tcp").getJSONObject("settings").getString("rewriteNetwork"));
        assertEquals("direct", findOutbound(direct, "dns-tcp").getJSONObject("settings")
                .getJSONArray("rules").getJSONObject(0).getString("action"));
        assertFalse(direct.has("dns"));

        JSONObject udp = new Profile(server()).config(1080, options(AppSettings.DNS_UDP));
        assertEquals("udp", findOutbound(udp, "dns-tcp").getJSONObject("settings").getString("rewriteNetwork"));
        // Remote UDP DNS must be proxied, not sent outside the tunnel.
        assertEquals("udp://1.1.1.1:53", udp.getJSONObject("dns").getJSONArray("servers").getString(0));
        assertFalse(findOutbound(udp, "dns-tcp").getJSONObject("settings")
                .toString().contains("\"direct\""));

        JSONObject doh = new Profile(server()).config(1080, options(AppSettings.DNS_DOH));
        assertFalse(findOutbound(doh, "dns-tcp").getJSONObject("settings").has("rules"));
        assertEquals("https://1.1.1.1/dns-query", doh.getJSONObject("dns").getJSONArray("servers").getString(0));

        JSONObject doq = new Profile(server()).config(1080, options(AppSettings.DNS_DOQ));
        assertEquals("quic+local://1.1.1.1", doq.getJSONObject("dns").getJSONArray("servers").getString(0));

    }

    @Test public void adBlockSparesMediaAndLoginCdns() throws Exception {
        java.util.Set<String> domains=new java.util.HashSet<>();
        for(String domain:TunnelOptions.adDomains())domains.add(domain);
        assertFalse("fbcdn.net serves photos/videos, not ads: "+domains.contains("fbcdn.net"),domains.contains("fbcdn.net"));
        assertFalse("facebook.net hosts media/SDK, not only ads: "+domains.contains("facebook.net"),domains.contains("facebook.net"));
        assertTrue(domains.contains("doubleclick.net"));
    }

    @Test public void websocketAlpnIsHttp11OnlyAndUnknownScyBecomesAuto() throws Exception {
        JSONObject data = server().put("alpn", "h2,http/1.1").put("scy", "tls");
        JSONObject config = new Profile(data).config(1080); // must not throw for scy "tls"
        JSONObject proxy = findOutbound(config, "proxy");
        JSONArray alpn = proxy.getJSONObject("streamSettings").getJSONObject("tlsSettings").getJSONArray("alpn");
        assertEquals(1, alpn.length());
        assertEquals("http/1.1", alpn.getString(0));
        assertEquals("auto", proxy.getJSONObject("settings").getJSONArray("vnext").getJSONObject(0)
                .getJSONArray("users").getJSONObject(0).getString("security"));
        assertEquals("tls", new Profile(data).value.getString("scy")); // the stored profile is unchanged
    }

    @Test public void gamingDisablesMuxAndFastOpenIsSet() throws Exception {
        JSONObject data = server().put("mux", true);
        JSONObject config = new Profile(data).config(1080, options(AppSettings.DNS_DOH));
        assertFalse(findOutbound(config, "proxy").has("mux"));
        assertTrue(findOutbound(config, "proxy").getJSONObject("streamSettings").getJSONObject("sockopt").getBoolean("tcpFastOpen"));
        assertTrue(new Profile(data).config(1080).getJSONArray("outbounds").getJSONObject(0).has("mux"));
    }

    @Test public void ipv6IsBlockedWhenTheOptionIsOff() throws Exception {
        TunnelOptions off = new TunnelOptions(AppSettings.MODE_VPN, AppSettings.AUTO_OFF,
                false, false, false, false, false, "", AppSettings.DNS_DOH, "1.1.1.1", "1.1.1.1",
                AppSettings.ROUTING_ALL, new LinkedHashSet<>(), new LinkedHashSet<>(),
                false, true, false, true, 8181, AppSettings.SHARE_PROXY, false, "sni", "", false);
        JSONObject blocked = new Profile(server()).config(1080, off);
        boolean ipv6Rule = false;
        JSONArray rules = blocked.getJSONObject("routing").getJSONArray("rules");
        for (int n = 0; n < rules.length(); n++) {
            JSONArray ips = rules.getJSONObject(n).optJSONArray("ip");
            if (ips != null && ips.toString().contains("::/0")) ipv6Rule = true;
        }
        assertTrue("IPv6 must be blackholed when disabled, not leaked", ipv6Rule);
        assertEquals("blackhole", findOutbound(blocked, "block").getString("protocol"));
        // AAAA answers must be suppressed too, or apps wait on the blackhole.
        JSONArray dnsRules = findOutbound(blocked, "dns-tcp").getJSONObject("settings").getJSONArray("rules");
        boolean aaaaSuppressed = false;
        for (int n = 0; n < dnsRules.length(); n++)
            if ("28".equals(dnsRules.getJSONObject(n).optString("qType"))
                    && "return".equals(dnsRules.getJSONObject(n).optString("action"))) aaaaSuppressed = true;
        assertTrue("AAAA must be answered empty while IPv6 is off", aaaaSuppressed);
        // The core's own dials must also prefer IPv4 while IPv6 is off.
        assertEquals("UseIPv4", blocked.getJSONObject("dns").optString("queryStrategy"));
        // Enabled (and the legacy path) tunnels IPv6 instead of blocking it.
        JSONObject on = new Profile(server()).config(1080, options(AppSettings.DNS_DOH));
        assertFalse(on.toString().contains("::/0"));
        assertFalse(on.getJSONObject("dns").has("queryStrategy"));
        assertFalse(new Profile(server()).config(1080).toString().contains("::/0"));
    }

    @Test public void dotBypassBlockedAndQuicOffByDefault() throws Exception {
        JSONObject config = new Profile(server()).config(1080, options(AppSettings.DNS_DOH));
        JSONArray rules = config.getJSONObject("routing").getJSONArray("rules");
        boolean dotBlocked = false, quicBlocked = false;
        for (int n = 0; n < rules.length(); n++) {
            JSONObject r = rules.getJSONObject(n);
            if ("853".equals(r.optString("port")) && "block".equals(r.optString("outboundTag"))) dotBlocked = true;
            if ("udp".equals(r.optString("network")) && "443".equals(r.optString("port"))
                    && "block".equals(r.optString("outboundTag"))) quicBlocked = true;
        }
        assertTrue("Direct DoT to port 853 must be blocked so apps use VPN DNS", dotBlocked);
        assertTrue("QUIC must be blocked by default on this server", quicBlocked);
        assertEquals("dns-tcp", findOutbound(config, "dns-tcp").getString("tag"));
        assertEquals("proxy", findOutbound(config, "dns-tcp").getJSONObject("streamSettings")
                .getJSONObject("sockopt").getString("dialerProxy"));
    }

    @Test public void publicRoutesExcludePrivateAndLoopback() throws Exception {
        String[] routes = TunnelOptions.publicRoutes();
        for (String address : new String[]{"10.0.0.1", "127.0.0.1", "172.16.0.1", "192.168.1.1", "169.254.1.1", "0.1.2.3"}) {
            assertFalse(address + " must bypass the tunnel", covers(routes, address));
        }
        for (String address : new String[]{"1.1.1.1", "8.8.8.8", "93.184.216.34", "142.250.1.1", "196.10.1.1"}) {
            assertTrue(address + " must go through the tunnel", covers(routes, address));
        }
    }
    private static boolean covers(String[] routes, String address) {
        String[] octets = address.split("\\.");
        long ip = (Long.parseLong(octets[0]) << 24) | (Long.parseLong(octets[1]) << 16)
                | (Long.parseLong(octets[2]) << 8) | Long.parseLong(octets[3]);
        for (int n = 0; n < routes.length; n += 2) {
            String[] base = routes[n].split("\\.");
            long network = (Long.parseLong(base[0]) << 24) | (Long.parseLong(base[1]) << 16)
                    | (Long.parseLong(base[2]) << 8) | Long.parseLong(base[3]);
            int prefix = Integer.parseInt(routes[n + 1]);
            long mask = prefix == 0 ? 0 : (0xffffffffL << (32 - prefix)) & 0xffffffffL;
            if ((ip & mask) == (network & mask)) return true;
        }
        return false;
    }

    /** Run with XRAY_TEST_BINARY=/path/to/xray to validate against the real pinned core. */
    @Test public void generatedConfigsPassXrayValidation() throws Exception {
        String binary = System.getenv("XRAY_TEST_BINARY");
        if (binary == null || binary.isEmpty()) return;
        for (String dns : new String[]{AppSettings.DNS_DOH, AppSettings.DNS_DOQ, AppSettings.DNS_UDP}) {
            File file = Files.createTempFile("sni-xray-", ".json").toFile();
            Files.write(file.toPath(), new Profile(server()).config(1080, options(dns)).toString().getBytes(StandardCharsets.UTF_8));
            Process process = new ProcessBuilder(binary, "run", "-test", "-config", file.getAbsolutePath())
                    .redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(dns + ": " + output, process.waitFor() == 0);
            assertTrue(output.contains("Configuration OK"));
            file.delete();
        }
    }
}
