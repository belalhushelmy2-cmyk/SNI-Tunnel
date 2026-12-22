package com.snitunnel.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class Profile {
    public final JSONObject value;
    public Profile(JSONObject data) throws Exception {
        value = new JSONObject(data.toString());
        String address = value.optString("add").trim();
        if (address.isEmpty() || address.contains("\n") || address.contains("/")) throw new Exception("Missing or invalid server address");
        int port = value.optInt("port", 0);
        if (port < 1 || port > 65535) throw new Exception("Server port must be 1–65535");
        if (!UUID.fromString(value.getString("id")).toString().equalsIgnoreCase(value.getString("id"))) throw new Exception("Invalid VMess UUID");
        String transport = value.optString("net", "tcp");
        if (!transport.equals("tcp") && !transport.equals("ws") && !transport.equals("grpc")) throw new Exception("Supported transports: TCP, WebSocket and gRPC");
        if (value.optInt("aid",0) != 0) throw new Exception("Legacy alterId must be zero");
        String tls = value.optString("tls", "");
        if (!tls.isEmpty() && !tls.equals("none") && !tls.equals("tls")) throw new Exception("Only standard TLS or plain VMess is supported");
        // Providers sometimes put a transport value (e.g. "tls") in scy. It is
        // kept as received and normalized to "auto" only when building the core
        // config, so imported links are never silently rewritten.
        value.optString("scy", "auto");
        if (!value.has("localId")) value.put("localId", UUID.randomUUID().toString());
    }
    public String name() {
        String name = value.optString("ps", "").trim();
        return name.isEmpty() ? value.optString("add") : name;
    }
    public String id() { return value.optString("localId"); }
    public static List<Profile> parse(String raw) throws Exception {
        raw = raw.trim();
        if (raw.length() > 1024*1024) throw new Exception("Import exceeds 1 MB");
        if (raw.isEmpty()) throw new Exception("Paste a vmess:// link first");
        List<Profile> result = new ArrayList<>();
        if (raw.startsWith("[")) {
            JSONArray array = new JSONArray(raw);
            for (int n=0;n<array.length();n++) result.add(new Profile(array.getJSONObject(n)));
        } else if (raw.startsWith("{")) result.add(new Profile(new JSONObject(raw)));
        else {
            if (!raw.startsWith("vmess://")) raw = decode(raw);
            for (String line : raw.split("\\r?\\n")) {
                if (line.trim().isEmpty()) continue;
                if (!line.trim().startsWith("vmess://")) throw new Exception("Only VMess links and VMess JSON profiles are supported");
                Profile p = new Profile(new JSONObject(decode(line.trim().substring(8))));
                p.value.put("localId", UUID.randomUUID().toString());
                result.add(p);
            }
        }
        if (result.isEmpty()) throw new Exception("No profiles found");
        // Imports always append as distinct profiles, including identical names.
        for (Profile p : result) p.value.put("localId", UUID.randomUUID().toString());
        return result;
    }
    private static String decode(String value) {
        return new String(Base64.getDecoder().decode(value.replace('-','+').replace('_','/').replaceAll("\\s", "")), StandardCharsets.UTF_8);
    }
    public void validateForSave() throws Exception {
        JSONObject fields=new JSONObject(value.toString()).put("allowInsecure",false);
        new Profile(fields).config(1080);
    }
    public JSONObject config(int port) throws Exception {
        return config(port, TunnelOptions.legacy());
    }

    /** Builds the Xray config for one connection. The core binary is never modified. */
    public JSONObject config(int port, TunnelOptions options) throws Exception {
        JSONObject v = value;
        String security = v.optString("scy", "auto");
        if (!java.util.Arrays.asList("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero").contains(security))
            security = "auto";
        JSONObject user = new JSONObject().put("id",v.getString("id")).put("security",security);
        JSONObject node = new JSONObject().put("address",v.getString("add")).put("port",v.getInt("port")).put("users",new JSONArray().put(user));
        String net=v.optString("net","tcp");
        JSONObject stream = new JSONObject().put("network",net);
        if (v.optString("tls").equals("tls")) {
            String sni=v.optString("sni");
            if (sni.isEmpty()) sni=v.optString("host");
            if (sni.isEmpty()) sni=v.getString("add");
            stream.put("security","tls").put("tlsSettings",tlsOptions(v,sni));
        }
        if (net.equals("ws")) stream.put("wsSettings",new JSONObject().put("path",v.optString("path","/")).put("host",v.optString("host")));
        if (net.equals("grpc")) stream.put("grpcSettings",new JSONObject().put("serviceName",v.optString("path")));
        JSONObject outbound = new JSONObject().put("tag","proxy").put("protocol","vmess").put("settings",new JSONObject().put("vnext",new JSONArray().put(node))).put("streamSettings",stream);
        if(v.optBoolean("mux",false)&&!options.gaming)outbound.put("mux",new JSONObject().put("enabled",true).put("concurrency",8));
        if(options.gaming)stream.put("sockopt",new JSONObject().put("tcpFastOpen",true));
        // TLS Fragment is a TCP transport final mask in this core. tlsFragment sockopt
        // is silently ignored by Xray 26.10.21, so never emit it.
        if(options.tlsFragment){
            JSONObject fragment=new JSONObject().put("type","fragment").put("settings",new JSONObject()
                .put("packets","tlshello").put("length","100-200").put("delay","10-20").put("maxSplit","2-4"));
            stream.put("finalmask",new JSONObject().put("tcp",new JSONArray().put(fragment)));
        }
        JSONArray outbounds=new JSONArray().put(outbound);
        if(options.doubleVpn&&options.exitProfile!=null){
            JSONObject exitConfig=new Profile(options.exitProfile).config(1080,TunnelOptions.legacy());
            JSONObject exitOutbound=exitConfig.getJSONArray("outbounds").getJSONObject(0);
            exitOutbound.put("tag","exit");outbounds.put(exitOutbound);
            JSONObject sockopt=stream.optJSONObject("sockopt");
            if(sockopt==null){sockopt=new JSONObject();stream.put("sockopt",sockopt);}
            sockopt.put("dialerProxy","exit");
        }

        JSONObject inbound = new JSONObject().put("listen","127.0.0.1").put("port",port).put("protocol","socks").put("settings",new JSONObject().put("auth","noauth").put("udp",true));
        if(options.adBlock)inbound.put("sniffing",new JSONObject().put("enabled",true)
            .put("destOverride",new JSONArray().put("http").put("tls")).put("routeOnly",true));
        JSONArray inbounds=new JSONArray().put(inbound);
        if(options.isProxyOnly()||options.shareVpnHotspot||options.shareLan){
            String listen=(options.shareVpnHotspot||options.shareLan)?"0.0.0.0":"127.0.0.1";
            inbounds.put(new JSONObject().put("listen",listen).put("port",options.proxyPort)
                .put("protocol","mixed").put("settings",options.inboundAuth()).put("tag","shared"));
        }

        // Android's resolver sends UDP DNS even when VMess/TCP forwarding works.
        // The dns outbound either forwards the wire query (direct) or answers it
        // through Xray's own DNS client (hijack) when a remote DNS type is chosen.
        String dnsType=options.dnsType==null?"tcp":options.dnsType;
        boolean hijack="doh".equals(dnsType)||"doq".equals(dnsType);
        // UDP is a first-class remote DNS mode: it must traverse the tunnel like
        // DoH/DoQ/UDP, not bypass it with a direct rule.
        boolean proxiedUdp="udp".equals(dnsType);
        JSONObject dnsSettings=new JSONObject().put("rewriteNetwork","udp".equals(dnsType)?"udp":"tcp");
        JSONArray dnsRules=new JSONArray();
        // While IPv6 is off, answer AAAA with an empty result: handing out IPv6
        // addresses for a blackholed route makes apps hang on connection timeouts.
        if(!options.ipv6)dnsRules.put(new JSONObject().put("qType","28").put("action","return"));
        if(!hijack&&!proxiedUdp)dnsRules.put(new JSONObject().put("action","direct"));
        if(dnsRules.length()>0)dnsSettings.put("rules",dnsRules);
        JSONObject dns = new JSONObject().put("tag","dns-tcp").put("protocol","dns")
            .put("settings",dnsSettings)
            .put("streamSettings",new JSONObject().put("sockopt",new JSONObject().put("dialerProxy","proxy")));
        outbounds.put(dns);
        JSONObject rule = new JSONObject().put("type","field").put("network","udp").put("port","53").put("outboundTag","dns-tcp");
        JSONArray rules=new JSONArray().put(rule);
        // Android Private DNS and some apps bypass the VPN's DNS by sending
        // DoT on port 853. Blocking it makes them fall back to the VPN's own
        // DNS, which respects the IPv6 setting and never hangs on port 853.
        // Port 443 is left alone: the core's own DoH uses it to resolve names.
        outbounds.put(new JSONObject().put("tag","block").put("protocol","blackhole")
            .put("settings",new JSONObject().put("response",new JSONObject().put("type","none"))));
        rules.put(new JSONObject().put("type","field").put("network","tcp,udp").put("port","853").put("outboundTag","block"));
        if(options.blockQuic||options.adBlock||!options.ipv6){
            if(options.blockQuic)rules.put(new JSONObject().put("type","field").put("network","udp").put("port","443").put("outboundTag","block"));
            if(options.adBlock){
                JSONArray domains=new JSONArray();
                for(String domain:TunnelOptions.adDomains())domains.put("domain:"+domain);
                rules.put(new JSONObject().put("type","field").put("domain",domains).put("outboundTag","block"));
            }
            // IPv6 is captured by the VPN so it cannot leak; the option decides
            // whether it is tunneled (on) or blackholed (off).
            if(!options.ipv6)rules.put(new JSONObject().put("type","field").put("ip",new JSONArray().put("::/0")).put("outboundTag","block"));
        }
        JSONObject config=new JSONObject().put("log",new JSONObject().put("loglevel","warning"))
            .put("inbounds",inbounds).put("outbounds",outbounds)
            .put("routing",new JSONObject().put("rules",rules));
        if(hijack||proxiedUdp){
            JSONObject dnsConfig=new JSONObject().put("servers",new JSONArray().put(dnsServerEntry(dnsType,options.dnsServer)));
            // While IPv6 is off, the core's own dials must not prefer AAAA either.
            if(!options.ipv6)dnsConfig.put("queryStrategy","UseIPv4");
            config.put("dns",dnsConfig);
        }
        return config;
    }
    private static String dnsServerEntry(String type,String server){
        String host=server.trim().isEmpty()?"1.1.1.1":server.trim();
        if("doq".equals(type))return "quic+local://"+host;
        if("udp".equals(type))return "udp://"+host+":53";
        switch(host){
            // IP-literal URLs skip the bootstrap resolution of the DoH hostname:
            // that lookup can hang when the phone resolver is unusable, which
            // would leave the tunnel without any DNS.
            case "1.1.1.1":return "https://1.1.1.1/dns-query";
            case "8.8.8.8":return "https://8.8.8.8/dns-query";
            case "9.9.9.9":return "https://9.9.9.9/dns-query";
            case "94.140.14.14":return "https://94.140.14.14/dns-query";
            default:return "https://"+host+"/dns-query";
        }
    }
    private static JSONObject tlsOptions(JSONObject profile,String sni)throws Exception {
        JSONObject options=new JSONObject().put("serverName",sni);
        if(profile.optBoolean("_sessionTls12",false))options.put("minVersion","1.2").put("maxVersion","1.2");
        String pin=profile.optString("pinnedPeerCertSha256","").trim();
        String verifyName=profile.optString("verifyPeerCertByName","").trim();
        if(!pin.isEmpty()) {
            if(!pin.matches("(?i)[0-9a-f]{64}"))throw new Exception("Certificate pin must be 64 hexadecimal characters");
            options.put("pinnedPeerCertSha256",pin);
        }
        if(!verifyName.isEmpty())options.put("verifyPeerCertByName",verifyName);
        String alpn=profile.optString("alpn","").trim();
        if(profile.optString("net","tcp").equals("ws")&&!alpn.isEmpty()){
            // WebSocket upgrades run over HTTP/1.1. Offering h2 makes the server
            // pick HTTP/2 and the upgrade fails ("protocol h2 is not supported").
            boolean http11=false;
            for(String name:alpn.split(","))if(name.trim().equals("http/1.1"))http11=true;
            alpn=http11?"http/1.1":"";
        }
        if(!alpn.isEmpty()){JSONArray names=new JSONArray();for(String name:alpn.split(","))if(!name.trim().isEmpty())names.put(name.trim());options.put("alpn",names);}
        String fingerprint=profile.optString("fp","").trim();if(!fingerprint.isEmpty())options.put("fingerprint",fingerprint);
        if(profile.optBoolean("_sessionTls12",false))options.put("fingerprint","unsafe"); // Native Go TLS honors version bounds; browser presets override them.
        if(profile.optBoolean("allowInsecure",false)&&pin.isEmpty())throw new Exception("Allow insecure certificate discovery has not completed.");
        return options;
    }

}
