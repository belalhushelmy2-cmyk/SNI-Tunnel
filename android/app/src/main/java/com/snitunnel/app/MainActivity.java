package com.snitunnel.app;

import android.app.*;
import android.content.*;
import android.content.ClipboardManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.RouteInfo;
import android.net.Uri;
import android.net.VpnService;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Phone UI modelled on the V2Ray Tunnel settings screens; TV keeps a leanback rail. */
public final class MainActivity extends Activity {
    private static final String S_CONNECTION="connection", S_CONFIGS="configs", S_USAGE="usage", S_SETTINGS="settings";
    private static final String S_CONN="settings_connection", S_ANTI="settings_anti", S_ADVANCED="settings_advanced";
    private static final String S_DNS="settings_dns", S_ROUTING="settings_routing", S_HOTSPOT="settings_hotspot";
    private static final String S_APPEARANCE="appearance", S_THEMES="themes", S_LANGUAGE="language";
    private static final String S_DIAGNOSTICS="diagnostics", S_ACTIVITY="activity", S_SNI="sni";
    private static final String[] TABS={"Connection","Configs","Usage","Settings"};
    private static final int[] TAB_ICONS={R.drawable.ic_nav_connection,R.drawable.ic_nav_configs,R.drawable.ic_nav_usage,R.drawable.ic_nav_settings};

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Deque<String> backStack=new ArrayDeque<>();
    private final Map<String,Long> latencies=new HashMap<>();
    private final Set<String> pinging=new HashSet<>();
    private final List<LinearLayout> settingsCards=new ArrayList<>();
    private ProfileStore store;private AppSettings settings;private UsageStore usage;
    private List<Profile> profiles=new ArrayList<>();
    private LinearLayout root,content,topBar,sidebar,bottomBar,serverList;
    private ScrollView scroll;
    private TextView title,subtitle,statusText,connectAction,serverTitle,downValue,upValue,sessionValue,latencyValue,feedback,usageTotal,heroState,serverPing,lastEventText,exitIpText,directIpText,routingVerdict;
    private EditText search,importBox,dnsServerBox,bootstrapBox,hostBox,portBox,userBox,passBox;
    private boolean tv,readable=true,sortLatency,favoritesOnly;
    private ConnectivityManager.NetworkCallback hotspotCallback;
    private String lastHotspotSsid,lastAnimatedScreen;
    private android.animation.ObjectAnimator pulse;
    private ProgressBar connectProgress;
    private String screen=S_CONNECTION,query="",settingsQuery="";
    private Theme theme;
    private final Runnable tick=new Runnable(){public void run(){refreshStatus();handler.postDelayed(this,1000);}};

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        store=new ProfileStore(this);settings=new AppSettings(this);usage=new UsageStore(this);
        tv=BuildConfig.FLAVOR.equals("tv")||getSystemService(UiModeManager.class).getCurrentModeType()==Configuration.UI_MODE_TYPE_TELEVISION;
        theme=Theme.current(this,settings);
        screen=saved==null?S_CONNECTION:saved.getString("screen",S_CONNECTION);
        load();
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            int left,top,right,bottom;
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                left=safe.left;top=safe.top;right=safe.right;bottom=safe.bottom;
            }else{
                left=insets.getSystemWindowInsetLeft();top=insets.getSystemWindowInsetTop();
                right=insets.getSystemWindowInsetRight();bottom=insets.getSystemWindowInsetBottom();
                DisplayCutout cutout=insets.getDisplayCutout();
                if(cutout!=null){left=Math.max(left,cutout.getSafeInsetLeft());top=Math.max(top,cutout.getSafeInsetTop());right=Math.max(right,cutout.getSafeInsetRight());bottom=Math.max(bottom,cutout.getSafeInsetBottom());}
            }
            view.setPadding(left,top,right,bottom);return insets;
        });
        topBar=new LinearLayout(this);topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12),dp(6),dp(14),dp(2));root.addView(topBar);
        LinearLayout body=new LinearLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        if(tv){
            sidebar=new LinearLayout(this);sidebar.setOrientation(LinearLayout.VERTICAL);
            sidebar.setPadding(dp(14),dp(20),dp(14),dp(16));
            ScrollView navigation=new ScrollView(this);navigation.setFillViewport(true);navigation.addView(sidebar);
            body.addView(navigation,new LinearLayout.LayoutParams(dp(210),-1));
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(tv?26:18),dp(8),dp(tv?26:18),dp(24));scroll.addView(content);
        if(!tv)bottomBar=bottomBar();
        if(bottomBar!=null)root.addView(bottomBar);
        setContentView(root);root.requestApplyInsets();render();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},20);
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putString("screen",screen);super.onSaveInstanceState(out);}
    @Override protected void onResume(){
        super.onResume();handler.post(tick);registerHotspotWatch();
    }
    @Override protected void onPause(){
        handler.removeCallbacks(tick);unregisterHotspotWatch();super.onPause();
    }
    private void registerHotspotWatch(){
        if(tv||!settings.hotspotConnect()||hotspotCallback!=null)return;
        ConnectivityManager manager=getSystemService(ConnectivityManager.class);
        if(manager==null)return;
        hotspotCallback=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network network){checkHotspot(network);}
            @Override public void onLinkPropertiesChanged(Network network,LinkProperties properties){checkHotspot(network);}
        };
        try{manager.registerDefaultNetworkCallback(hotspotCallback);}catch(Exception e){hotspotCallback=null;}
    }
    private void unregisterHotspotWatch(){
        if(hotspotCallback==null)return;
        try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(hotspotCallback);}catch(Exception ignored){}
        hotspotCallback=null;
    }
    /** A hotspot that shares SNI Tunnel answers on the gateway at the proxy port. */
    private void checkHotspot(Network network){
        ConnectivityManager manager=getSystemService(ConnectivityManager.class);
        LinkProperties properties=manager==null?null:manager.getLinkProperties(network);
        if(properties==null)return;
        String gateway=null;
        for(RouteInfo route:properties.getRoutes()){
            if(route.isDefaultRoute()&&route.getGateway() instanceof java.net.Inet4Address){
                gateway=route.getGateway().getHostAddress();break;
            }
        }
        if(gateway==null)return;
        final String host=gateway;
        final String target=gateway+":"+settings.proxyPort();
        if(target.equals(lastHotspotSsid))return;
        new Thread(()->{
            boolean open=false;
            try(Socket socket=new Socket()){
                socket.connect(new InetSocketAddress(host,settings.proxyPort()),1500);open=true;
            }catch(Exception ignored){}
            if(open){
                lastHotspotSsid=target;
                handler.post(()->{if(!TunnelService.active)prepare(false);});
            }
        },"hotspot-probe").start();
    }
    @Override public void onBackPressed(){if(!backStack.isEmpty())back();else if(!S_CONNECTION.equals(screen))go(S_CONNECTION);else super.onBackPressed();}

    // ------------------------------------------------------------------ navigation
    private void go(String target){if(target.equals(screen))return;backStack.push(screen);screen=target;render();scroll.post(()->scroll.scrollTo(0,0));}
    private void back(){screen=backStack.isEmpty()?S_CONNECTION:backStack.pop();render();scroll.post(()->scroll.scrollTo(0,0));}
    private void tab(int index){
        backStack.clear();
        screen=new String[]{S_CONNECTION,S_CONFIGS,S_USAGE,S_SETTINGS}[index];
        render();scroll.post(()->scroll.scrollTo(0,0));
    }
    private String parentLabel(String value){
        if(S_CONN.equals(value)||S_ANTI.equals(value)||S_ADVANCED.equals(value)||S_DNS.equals(value)||S_ROUTING.equals(value)||S_HOTSPOT.equals(value))return "Settings";
        if(S_APPEARANCE.equals(value)||S_THEMES.equals(value)||S_LANGUAGE.equals(value))return "Appearance";
        if(S_SNI.equals(value))return "Configs";
        return "Settings";
    }

    private void render(){
        theme=Theme.current(this,settings);
        if(pulse!=null){pulse.cancel();pulse=null;}
        statusText=null;connectAction=null;serverTitle=null;downValue=null;upValue=null;sessionValue=null;
        latencyValue=null;feedback=null;usageTotal=null;heroState=null;serverPing=null;lastEventText=null;
        exitIpText=null;directIpText=null;routingVerdict=null;
        connectProgress=null;dnsServerBox=null;bootstrapBox=null;hostBox=null;
        portBox=null;userBox=null;passBox=null;serverList=null;search=null;importBox=null;settingsCards.clear();
        content.removeAllViews();topBar.removeAllViews();if(sidebar!=null)sidebar.removeAllViews();
        root.setBackgroundColor(theme.bg);content.setBackgroundColor(theme.bg);
        if(!backStack.isEmpty()){
            Button back=button(topBar,"‹  "+parentLabel(screen),v->back(),false);
            back.setTextSize(16);back.setBackgroundColor(Color.TRANSPARENT);back.setPadding(dp(4),dp(4),dp(12),dp(4));
        }else{
            TextView brand=label(topBar,"SNI TUNNEL",15,theme.accent,true);
            brand.setLetterSpacing(0.1f);
        }
        if(tv)renderRail();
        title=label(content,screenTitle(screen),tv?30:29,theme.text,true);
        subtitle=label(content,screenSubtitle(screen),13,theme.muted,false);
        space(content,8);
        switch(screen){
            case S_CONNECTION:connectionScreen();break;
            case S_CONFIGS:configsScreen();break;
            case S_USAGE:usageScreen();break;
            case S_SETTINGS:settingsScreen();break;
            case S_CONN:connectionSettings();break;
            case S_ANTI:antiCensorship();break;
            case S_ADVANCED:advancedModes();break;
            case S_DNS:dnsScreen();break;
            case S_ROUTING:routingScreen();break;
            case S_HOTSPOT:hotspotScreen();break;
            case S_APPEARANCE:appearanceScreen();break;
            case S_THEMES:themesScreen();break;
            case S_LANGUAGE:languageScreen();break;
            case S_DIAGNOSTICS:diagnosticsScreen();break;
            case S_ACTIVITY:activityScreen();break;
            case S_SNI:sniScreen();break;
        }
        if(feedback==null){feedback=label(content,"",13,theme.accent,false);}
        space(content,10);
        if(bottomBar!=null)updateBottomBar();
        refreshStatus();
        if(!screen.equals(lastAnimatedScreen)){
            lastAnimatedScreen=screen;
            content.setAlpha(0f);content.setTranslationY(dp(10));
            content.animate().alpha(1f).translationY(0f).setDuration(180)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        if(tv){View first=firstFocusable(content);if(first!=null)first.post(first::requestFocus);}
    }
    private String screenTitle(String s){
        switch(s){
            case S_CONNECTION:return "Connection";case S_CONFIGS:return "Configs";case S_USAGE:return "Usage";
            case S_SETTINGS:return "Settings";case S_CONN:return "Connection";case S_ANTI:return "Anti-censorship";
            case S_ADVANCED:return "Advanced Modes";case S_DNS:return "DNS";case S_ROUTING:return "Routing";
            case S_HOTSPOT:return "Hotspot sharing";case S_APPEARANCE:return "Appearance";case S_THEMES:return "Themes";
            case S_LANGUAGE:return "Language";case S_DIAGNOSTICS:return "Diagnostics";case S_ACTIVITY:return "Activity";
            case S_SNI:return "SNI profiles";default:return "Connection";
        }
    }
    private String screenSubtitle(String s){
        switch(s){
            case S_CONNECTION:return "Your connection. Your configuration.";
            case S_CONFIGS:return "Manage servers and TLS identities";
            case S_USAGE:return "Measured traffic on this device";
            case S_SETTINGS:return "Search or browse every setting";
            case S_CONN:return "How the tunnel starts and how it shows up on the system.";
            case S_ANTI:return "Tools that help your connection get past DPI filters and use zero-rated carrier packages.";
            case S_ADVANCED:return "Advanced connection features including ad blocking, gaming mode, and double VPN.";
            case S_DNS:return "Names inside the tunnel are resolved by the remote DNS. The config server's own name is resolved outside the tunnel by the bootstrap DNS.";
            case S_ROUTING:return "Choose which apps and networks go through the tunnel.";
            case S_HOTSPOT:return "Share this tunnel with other devices";
            case S_APPEARANCE:return "Make the app yours";
            case S_THEMES:return "Choose a palette";
            case S_LANGUAGE:return "Choose the display language";
            case S_DIAGNOSTICS:return "Inspect your connection";
            case S_ACTIVITY:return "Connection events and details";
            case S_SNI:return "Independent TLS server names";
            default:return "";
        }
    }
    private void renderRail(){
        label(sidebar,"SNI TUNNEL",19,theme.accent,true);
        label(sidebar,"ANDROID / TV",11,theme.muted,false);
        space(sidebar,6);
        String[] rail={"Connection","Configs","Usage","Settings"};
        for(int n=0;n<rail.length;n++){
            final int i=n;Button nav=button(sidebar,rail[n],v->tab(i),false);
            nav.setSelected(new String[]{S_CONNECTION,S_CONFIGS,S_USAGE,S_SETTINGS}[n].equals(tabFor(screen)));
            nav.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        }
        space(sidebar,12);
        button(sidebar,"Diagnostics",v->go(S_DIAGNOSTICS),false).setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        button(sidebar,"Activity",v->go(S_ACTIVITY),false).setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
    }
    private String tabFor(String s){
        if(S_CONFIGS.equals(s)||S_SNI.equals(s))return S_CONFIGS;
        if(S_USAGE.equals(s))return S_USAGE;
        if(S_SETTINGS.equals(s)||S_CONN.equals(s)||S_ANTI.equals(s)||S_ADVANCED.equals(s)||S_DNS.equals(s)||
                S_ROUTING.equals(s)||S_HOTSPOT.equals(s)||S_APPEARANCE.equals(s)||S_THEMES.equals(s)||S_LANGUAGE.equals(s))return S_SETTINGS;
        return S_CONNECTION;
    }
    private LinearLayout bottomBar(){
        LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(theme.card);bar.setPadding(dp(4),dp(6),dp(4),dp(10));
        for(int n=0;n<TABS.length;n++){
            final int i=n;
            LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);item.setPadding(dp(6),dp(7),dp(6),dp(5));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);
            ImageView icon=new ImageView(this);icon.setImageResource(TAB_ICONS[n]);icon.setColorFilter(theme.muted);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView text=label(item,TABS[n],11,theme.muted,false);text.setPadding(0,dp(2),0,0);
            item.addView(icon,0);item.setTag(new Object[]{icon,text});
            item.setOnClickListener(v->tab(i));bar.addView(item,p);
        }
        return bar;
    }
    private void updateBottomBar(){
        if(bottomBar==null)return;String active=tabFor(screen);
        for(int n=0;n<bottomBar.getChildCount();n++){
            LinearLayout item=(LinearLayout)bottomBar.getChildAt(n);
            Object[] tag=(Object[])item.getTag();
            boolean on=new String[]{S_CONNECTION,S_CONFIGS,S_USAGE,S_SETTINGS}[n].equals(active);
            int color=on?theme.accent:theme.muted;
            if(n==0&&TunnelService.active)color=TunnelService.verified?theme.positive:theme.warning;
            ImageView icon=(ImageView)tag[0];
            icon.setColorFilter(color);
            icon.animate().scaleX(on?1.12f:1f).scaleY(on?1.12f:1f).setDuration(160).start();
            ((TextView)tag[1]).setTextColor(on?theme.accent:theme.muted);
            GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(14));
            d.setColor(on?theme.accentSoft:Color.TRANSPARENT);item.setBackground(d);
        }
    }

    // ------------------------------------------------------------------ screens
    private void connectionScreen(){
        LinearLayout hero=card();hero.setBackground(shape(mix(theme.card,theme.accent,0.16f),accentBorder()));
        ImageView shield=new ImageView(this);shield.setImageResource(R.drawable.ic_nav_connection);shield.setColorFilter(theme.accent);
        shield.setLayoutParams(new LinearLayout.LayoutParams(dp(28),dp(28)));
        LinearLayout head=row(hero);head.addView(shield);
        label(head,"SNI TUNNEL",12,theme.accent,true);
        heroState=label(hero,"● Disconnected",13,theme.muted,true);
        statusText=label(hero,TunnelService.status,14,theme.muted,false);
        statusText.setMaxLines(3);statusText.setEllipsize(TextUtils.TruncateAt.END);
        connectAction=button(hero,"Connect",v->{if(TunnelService.active)stop();else prepare(false);},true);
        connectAction.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(52)));
        connectAction.setPadding(dp(14),dp(10),dp(14),dp(10));
        connectProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        connectProgress.setIndeterminate(true);
        connectProgress.setIndeterminateTintList(ColorStateList.valueOf(theme.accent));
        connectProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams=new LinearLayout.LayoutParams(-1,dp(3));
        progressParams.setMargins(0,dp(8),0,0);hero.addView(connectProgress,progressParams);

        LinearLayout active=card();label(active,"ACTIVE SERVER",10,theme.muted,true);
        serverTitle=label(active,selectedName(),17,theme.text,true);
        serverTitle.setSingleLine(true);serverTitle.setEllipsize(TextUtils.TruncateAt.END);
        serverPing=label(active,"",12,theme.muted,false);
        LinearLayout actions=row(active);
        button(actions,"Switch server",v->tab(1),false);button(actions,"SNI profiles",v->go(S_SNI),false);

        LinearLayout metrics=row(content);
        TextView[] down=metric(metrics,"DOWNLOAD","0 B/s","Current rate");downValue=down[0];
        TextView[] up=metric(metrics,"UPLOAD","0 B/s","Current rate");upValue=up[0];
        LinearLayout detail=row(content);
        TextView[] session=metric(detail,"SESSION","00:00","Since connection");sessionValue=session[0];
        TextView[] latency=metric(detail,"HTTPS LATENCY","Not measured","Through proxy");latencyValue=latency[0];

        if(settings.usageInBottomBar()){
            long[] totals=usage.last30Days();
            LinearLayout usageCard=card();label(usageCard,"USAGE · LAST 30 DAYS",10,theme.muted,true);
            label(usageCard,bytes(totals[0]+totals[1]),20,theme.text,true);
            label(usageCard,"Download "+bytes(totals[1])+"  ·  Upload "+bytes(totals[0]),12,theme.muted,false);
        }
        LinearLayout quick=card();label(quick,"CONNECTION ACTIONS",10,theme.muted,true);
        LinearLayout q=row(quick);button(q,"Verify now",v->verify(),false);button(q,"Reconnect",v->prepare(true),false);
        button(quick,"Connection details",v->go(S_DIAGNOSTICS),false);
        LinearLayout recent=card();label(recent,"LAST EVENT",10,theme.muted,true);
        lastEventText=label(recent,lastEvent(),12,theme.muted,false);
        if(settings.showSuggestions()){
            LinearLayout suggestion=card();label(suggestion,"MORE FROM THE DEVELOPER",10,theme.muted,true);
            label(suggestion,"SNI Tunnel for desktop and Android TV share the same private, self-hosted approach.",13,theme.muted,false);
        }
        label(content,"Whole-device VPN · app/core UID excluded. Proxy HTTPS and DNS are verified; see Diagnostics for coverage.",11,theme.muted,false);
    }
    private TextView[] metric(LinearLayout parent,String title,String initial,String detail){
        LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(12),dp(10),dp(12),dp(10));tile.setBackground(shape(theme.card,theme.border));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(tv?100:94),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));
        parent.addView(tile,p);
        label(tile,title,10,theme.muted,true);
        TextView value=label(tile,initial,tv?22:20,theme.text,true);
        value.setSingleLine(true);value.setEllipsize(TextUtils.TruncateAt.END);
        label(tile,detail,10,theme.muted,false);
        return new TextView[]{value};
    }
    private static String lastEvent(){
        String[] lines=Events.text().split("\n");
        for(int n=lines.length-1;n>=0;n--)if(!lines[n].trim().isEmpty())return lines[n];
        return "No events yet.";
    }

    private void configsScreen(){
        LinearLayout add=card();
        LinearLayout top=row(add);button(top,"+ Add server",v->edit(null),true);button(top,"Clipboard",v->clipboard(),false);
        label(add,"IMPORT SERVER PROFILES",10,theme.muted,true);
        importBox=input(add,"Paste server links or VMess JSON",true);importBox.setMinLines(2);importBox.setMaxLines(4);
        LinearLayout imports=row(add);button(imports,"Import",v->importText(importBox.getText().toString()),true);
        button(imports,"Import file",v->file(),false);
        search=input(content,"Search servers, address or SNI",false);search.setText(query);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();serverRows();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout filters=row(content);
        button(filters,"Favorites only",v->{favoritesOnly=!favoritesOnly;serverRows();},false).setSelected(favoritesOnly);
        button(filters,"SNI profiles",v->go(S_SNI),false);
        int duplicates=duplicateCount();
        if(duplicates>0)button(content,"Remove "+duplicates+" duplicate server(s)",v->removeDuplicates(),false);
        serverList=new LinearLayout(this);serverList.setOrientation(LinearLayout.VERTICAL);content.addView(serverList);
        serverRows();
    }
    private int duplicateCount(){return profiles.size()-ProfileDuplicates.unique(profiles).size();}
    private void removeDuplicates(){
        List<Profile> unique=ProfileDuplicates.unique(profiles);
        int removed=profiles.size()-unique.size();
        try{
            store.save(unique);
            boolean selectedRemoved=true;
            for(Profile p:unique)if(p.id().equals(store.selected()))selectedRemoved=false;
            if(selectedRemoved)store.select(unique.isEmpty()?"":unique.get(0).id());
            load();render();message("Removed "+removed+" duplicate server(s).");
        }catch(Exception e){message("Could not save profiles. Saved data was retained.");}
    }
    private void serverRows(){
        if(serverList==null)return;serverList.removeAllViews();
        List<Profile> shown=new ArrayList<>();
        for(Profile p:profiles){
            if(favoritesOnly&&!p.value.optBoolean("favorite",false))continue;
            if((p.name()+" "+p.value.optString("add")+" "+p.value.optString("sni")).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))shown.add(p);
        }
        shown.sort((a,b)->{
            if(sortLatency)return Long.compare(measured(a.id()),measured(b.id()));
            return a.name().compareToIgnoreCase(b.name());
        });
        for(Profile p:shown){
            LinearLayout item=card();boolean selected=p.id().equals(store.selected());
            item.setBackground(shape(selected?mix(theme.card,theme.accent,0.12f):theme.card,selected?accentBorder():theme.border));
            if(selected)label(item,"SELECTED",10,theme.accent,true);
            label(item,(p.value.optBoolean("favorite",false)?"★  ":"")+p.name(),16,theme.text,true);
            label(item,p.value.optString("add")+":"+p.value.optInt("port")+"  ·  "+p.value.optString("net","tcp")+" / "+p.value.optString("tls","none"),12,theme.muted,false);
            TextView pingLine=label(item,"SNI: "+p.value.optString("sni","default")+"  ·  "+pingText(p),12,theme.muted,false);
            autoPing(p,pingLine);
            LinearLayout a=row(item);
            button(a,selected?"Selected ✓":"Use",v->{
                if(selected){message("Already selected. Connect from Connection.");return;}
                store.select(p.id());serverRows();message("Server selected. Connect or Reconnect from Connection.");
            },!selected);
            button(a,"Edit",v->edit(p),false);button(a,"Test",v->test(p),false);
            LinearLayout b=row(item);button(b,"Favorite",v->{try{p.value.put("favorite",!p.value.optBoolean("favorite",false));store.save(profiles);serverRows();}catch(Exception e){message("Could not save favorite.");}},false);
            button(b,"Duplicate",v->duplicate(p),false);button(b,"More",v->serverMore(p),false);
        }
        if(shown.isEmpty())label(serverList,profiles.isEmpty()?"No servers yet. Add or import one above.":"No matching servers.",15,theme.muted,false);
    }
    private long measured(String id){Long ms=latencies.get(id);return ms==null||ms<0?Long.MAX_VALUE:ms;}
    private String pingText(Profile p){
        Long ms=latencies.get(p.id());
        if(ms==null)return pinging.contains(p.id())?"Ping: measuring…":"Ping: not tested";
        return ms<0?"Ping: unreachable":"Ping: "+ms+" ms";
    }
    /** Quick TCP reachability probe with the result shown in the row; at most four at once. */
    private void autoPing(Profile p,TextView line){
        if(latencies.containsKey(p.id())||pinging.contains(p.id())||pinging.size()>=4)return;
        pinging.add(p.id());
        new Thread(()->{
            long ms=-1;
            try(Socket socket=new Socket()){
                long began=System.nanoTime();
                socket.connect(new InetSocketAddress(p.value.optString("add"),p.value.optInt("port")),Math.min(settings.timeout(),5)*1000);
                ms=(System.nanoTime()-began)/1000000;
            }catch(Exception ignored){}
            final long result=ms;
            handler.post(()->{
                pinging.remove(p.id());latencies.put(p.id(),result);
                line.setText("SNI: "+p.value.optString("sni","default")+"  ·  "+pingText(p));
            });
        },"ping").start();
    }
    private void serverMore(Profile p){
        String[] options={"Export link","Delete server","Cancel"};
        new AlertDialog.Builder(this).setTitle(p.name()).setItems(options,(d,n)->{
            if(n==0)export(p);if(n==1)delete(p);
        }).show();
    }

    private void usageScreen(){
        long[] totals=usage.last30Days();
        LinearLayout total=card();label(total,"LAST 30 DAYS",10,theme.muted,true);
        usageTotal=label(total,bytes(totals[1]+totals[0]),30,theme.text,true);
        label(total,"Download "+bytes(totals[1])+"  ·  Upload "+bytes(totals[0]),13,theme.muted,false);
        LinearLayout chart=card();label(chart,"DAILY TRAFFIC",10,theme.muted,true);
        View bars=new UsageChart(this,usage.daily(30),theme);
        bars.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(150)));chart.addView(bars);
        LinearLayout options=card();toggleRow(options,R.drawable.ic_nav_usage,"Show in the bottom bar","Display usage on the Connection tab",
                settings.usageInBottomBar(),v->settings.usageInBottomBar(!settings.usageInBottomBar()));
        button(content,"Clear usage history",v->{
            new AlertDialog.Builder(this).setTitle("Clear usage history?").setMessage("Only local traffic totals are removed.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                        SharedPreferences.Editor e=getSharedPreferences("usage",0).edit();e.clear();e.apply();render();message("Usage history cleared.");
                    }).show();
        },false);
    }
    private static final class UsageChart extends View{
        private final Map<String,long[]> days;private final Theme t;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar=new RectF();
        private float progress=1f;private android.animation.ValueAnimator animator;
        UsageChart(Context c,Map<String,long[]> days,Theme t){super(c);this.days=days;this.t=t;}
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            animator=android.animation.ValueAnimator.ofFloat(0f,1f);
            animator.setDuration(450);
            animator.setInterpolator(new android.view.animation.DecelerateInterpolator());
            animator.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
            animator.start();
        }
        @Override protected void onDetachedFromWindow(){
            if(animator!=null)animator.cancel();
            super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);int w=getWidth(),h=getHeight();long max=1;
            for(long[] v:days.values())max=Math.max(max,v[0]+v[1]);
            float slot=(float)w/days.size();int n=0;
            paint.setColor(t.accentSoft);text.setColor(t.muted);text.setTextSize(dp(9));
            for(long[] v:days.values()){
                float height=(v[0]+v[1])/(float)max*(h-dp(24))*progress;float x=n*slot+dp(2);
                bar.set(x,h-height-dp(18),x+slot-dp(4),h-dp(18));
                canvas.drawRoundRect(bar,dp(3),dp(3),paint);
                if(n%6==0)canvas.drawText(n==days.size()-1?"now":String.valueOf(n-days.size()+1),x,h-dp(4),text);
                n++;
            }
        }
        private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    }

    private void settingsScreen(){
        EditText find=input(content,"Search settings",false);find.setText(settingsQuery);
        find.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){settingsQuery=s.toString();filterSettings();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout id=card();tagCard(id,"device id qr copy identity");label(id,"THIS DEVICE ID",10,theme.muted,true);
        LinearLayout idRow=row(id);
        android.graphics.Bitmap qrBitmap=DeviceId.qr(DeviceId.get(settings),dp(90));
        if(qrBitmap!=null){
            ImageView qr=new ImageView(this);qr.setImageBitmap(qrBitmap);
            qr.setLayoutParams(new LinearLayout.LayoutParams(dp(90),dp(90)));
            qr.setBackgroundColor(Color.WHITE);qr.setPadding(dp(4),dp(4),dp(4),dp(4));idRow.addView(qr);
        }
        LinearLayout idText=new LinearLayout(this);idText.setOrientation(LinearLayout.VERTICAL);
        TextView value=label(idText,DeviceId.get(settings),13,theme.text,false);value.setTextIsSelectable(true);
        value.setMaxWidth(dp(210));button(idText,"Copy",v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Device ID",DeviceId.get(settings)));
            message("Device ID copied.");
        },false);
        idRow.addView(idText,new LinearLayout.LayoutParams(0,-1,1));

        section("USAGE");
        LinearLayout usageCard=card();tagCard(usageCard,"usage bottom bar traffic 30 days");
        navRow(usageCard,R.drawable.ic_nav_usage,"Usage",bytes(usage.last30Days()[0]+usage.last30Days()[1])+" in the last 30 days",v->tab(2));
        toggleRow(usageCard,R.drawable.ic_nav_usage,"Show in the bottom bar","Display usage on the Connection tab",settings.usageInBottomBar(),v->settings.usageInBottomBar(!settings.usageInBottomBar()));

        section("APPEARANCE");
        LinearLayout appearance=card();tagCard(appearance,"appearance theme themes light dark system language suggestions");
        navRow(appearance,R.drawable.ic_nav_settings,"Appearance",capitalize(settings.theme()),v->go(S_APPEARANCE));
        navRow(appearance,R.drawable.ic_nav_configs,"Themes",capitalize(settings.palette()),v->go(S_THEMES));
        navRow(appearance,R.drawable.ic_nav_settings,"Language",settings.language(),v->go(S_LANGUAGE));
        toggleRow(appearance,R.drawable.ic_nav_configs,"Show suggestions","The developer's other apps, on the connection screen",settings.showSuggestions(),v->settings.showSuggestions(!settings.showSuggestions()));

        section("PROTECTION");
        LinearLayout protection=card();tagCard(protection,"protection connection vpn proxy anti censorship tls sni fragment advanced ads quic gaming double vpn dns routing");
        navRow(protection,R.drawable.ic_nav_connection,"Connection",modeLabel(),v->go(S_CONN));
        navRow(protection,R.drawable.ic_nav_settings,"Anti-censorship","TLS fragment and SNI override",v->go(S_ANTI));
        navRow(protection,R.drawable.ic_nav_configs,"Advanced Modes","Ad blocking, QUIC, gaming and double VPN",v->go(S_ADVANCED));
        navRow(protection,R.drawable.ic_nav_settings,"DNS",settings.dnsType().toUpperCase(Locale.US)+" · "+settings.dnsServer(),v->go(S_DNS));
        navRow(protection,R.drawable.ic_nav_settings,"Routing",routingLabel(),v->go(S_ROUTING));

        section("SHARING");
        LinearLayout sharing=card();tagCard(sharing,"sharing hotspot proxy port authentication lan");
        navRow(sharing,R.drawable.ic_nav_configs,"Hotspot sharing","Proxy port "+settings.proxyPort(),v->go(S_HOTSPOT));

        section("SYSTEM");
        LinearLayout system=card();tagCard(system,"diagnostics activity logs events system version");
        navRow(system,R.drawable.ic_nav_usage,"Diagnostics","Live connection details",v->go(S_DIAGNOSTICS));
        navRow(system,R.drawable.ic_nav_configs,"Activity","Connection events and details",v->go(S_ACTIVITY));
        label(content,"Version "+BuildConfig.VERSION_NAME+"  ·  Xray core unchanged",11,theme.muted,false);
    }
    private String localAddress(){
        try{
            WifiManager wifi=getSystemService(WifiManager.class);
            int ip=wifi!=null&&wifi.getConnectionInfo()!=null?wifi.getConnectionInfo().getIpAddress():0;
            if(ip!=0)return String.format(Locale.US,"%d.%d.%d.%d",ip&255,(ip>>8)&255,(ip>>16)&255,(ip>>24)&255);
        }catch(Exception ignored){}
        return "192.168.43.1"; // standard Android hotspot gateway when no Wi-Fi IP is assigned
    }
    private String modeLabel(){return AppSettings.MODE_PROXY.equals(settings.connectionMode())?"Proxy only":"VPN";}
    private String routingLabel(){
        switch(settings.perAppMode()){
            case AppSettings.ROUTING_ALLOWED:return "VPN for selected apps";
            case AppSettings.ROUTING_DISALLOWED:return "Excluded apps";
            default:return "All apps (VPN enabled)";
        }
    }
    private static String capitalize(String value){return value.isEmpty()?value:Character.toUpperCase(value.charAt(0))+value.substring(1);}

    private void connectionSettings(){
        LinearLayout modes=card();
        selectCard(modes,R.drawable.ic_nav_connection,"VPN","All apps go through the tunnel. Recommended.",
                AppSettings.MODE_VPN.equals(settings.connectionMode()),v->{settings.connectionMode(AppSettings.MODE_VPN);render();});
        selectCard(modes,R.drawable.ic_nav_configs,"Proxy only","No VPN. Opens a SOCKS5 and HTTP proxy on this phone for the apps you set up.",
                AppSettings.MODE_PROXY.equals(settings.connectionMode()),v->{settings.connectionMode(AppSettings.MODE_PROXY);render();});
        section("AUTOMATIC SERVER SELECTION");
        LinearLayout auto=card();
        selectCard(auto,R.drawable.ic_nav_settings,"Off","Connects the config you selected.",
                AppSettings.AUTO_OFF.equals(settings.autoSelect()),v->{settings.autoSelect(AppSettings.AUTO_OFF);render();});
        selectCard(auto,R.drawable.ic_nav_usage,"All servers","Tests every config and connects the fastest.",
                AppSettings.AUTO_ALL.equals(settings.autoSelect()),v->{settings.autoSelect(AppSettings.AUTO_ALL);render();});
        int favorites=0;for(Profile p:profiles)if(p.value.optBoolean("favorite",false))favorites++;
        selectCard(auto,R.drawable.ic_nav_configs,"Favorites",
                favorites==0?"You have no favorites yet: star configs in Configs first.":favorites+" favorite server(s) are tested before connecting.",
                AppSettings.AUTO_FAVORITES.equals(settings.autoSelect()),v->{settings.autoSelect(AppSettings.AUTO_FAVORITES);render();});
        label(content,"If the connection goes bad, they are tested again and the VPN moves to the fastest. Configs limited to mobile data are never picked, and a config tapped in the widget's list is used as it is.",12,theme.muted,false);
        section("START");
        LinearLayout start=card();
        toggleRow(start,R.drawable.ic_nav_connection,"Connect to SNI Tunnel on a hotspot",
                "When this phone joins the hotspot of a phone that shares SNI Tunnel, connect through it while the app is open.",
                settings.hotspotConnect(),v->settings.hotspotConnect(!settings.hotspotConnect()));
        section("QUICK ACCESS");
        LinearLayout quick=card();
        navRow(quick,R.drawable.ic_nav_settings,"Add the Quick Settings tile","Connect and disconnect from the notification shade",v->quickTileHelp());
        label(content,"Android asks for confirmation. The tile acts on the selected config, exactly like the button in the app.",12,theme.muted,false);
        section("NOTIFICATION");
        LinearLayout notification=card();
        toggleRow(notification,R.drawable.ic_nav_usage,"Show speed in notification","ANDROID",
                settings.speedNotification(),v->settings.speedNotification(!settings.speedNotification()));
        label(content,"Live up/down speed in the ongoing notification. Uses a little more battery because it keeps updating while the app is in the background.",12,theme.muted,false);
    }
    private void quickTileHelp(){
        if(Build.VERSION.SDK_INT>=33){
            StatusBarManager bar=getSystemService(StatusBarManager.class);
            if(bar!=null){
                ComponentName tile=new ComponentName(this,QuickTileService.class);
                bar.requestAddTileService(tile,"SNI Tunnel",android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic_nav_connection),
                        getMainExecutor(),result->message(result==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED?"Tile added.":result==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED?"Tile already added.":"Tile was not added."));
                return;
            }
        }
        new AlertDialog.Builder(this).setTitle("Quick Settings tile")
                .setMessage("Open the notification shade, edit tiles and add SNI Tunnel. Tap the tile to connect or disconnect using the selected config.")
                .setPositiveButton("OK",null).show();
    }

    private void antiCensorship(){
        LinearLayout card=card();
        toggleRow(card,R.drawable.ic_nav_settings,"TLS Fragment","Splits TLS ClientHello packets to try to bypass SNI-based blocking. It may slow the connection.",
                settings.tlsFragment(),v->settings.tlsFragment(!settings.tlsFragment()));
        toggleRow(card,R.drawable.ic_nav_configs,"Global SNI Override","Overrides the SNI and Host header for all profiles. Allows zero-rated carrier packages (e.g. WhatsApp) to work across all configs at once.",
                settings.globalSniOverride(),v->settings.globalSniOverride(!settings.globalSniOverride()));
        if(settings.globalSniOverride()){
            hostBox=field(card,"Override host / SNI",settings.globalSniHost());
            button(card,"Save host",v->{
                String value=hostBox.getText().toString().trim();
                if(value.isEmpty()||value.contains("/")||value.matches(".*\\s.*")){message("Enter a hostname such as whatsapp.net.");return;}
                settings.globalSniHost(value);message("Global SNI override saved.");render();
            },true);
        }
    }

    private void advancedModes(){
        LinearLayout card=card();
        toggleRow(card,R.drawable.ic_nav_settings,"Ad & Tracker Blocker","Blocks intrusive ads, mobile banners, and tracking telemetry natively at the network level.",
                settings.adBlock(),v->settings.adBlock(!settings.adBlock()));
        toggleRow(card,R.drawable.ic_nav_settings,"Block QUIC","Apps such as YouTube and Instagram use TCP at once instead of waiting on UDP. Helps when videos stall to start.",
                settings.blockQuic(),v->settings.blockQuic(!settings.blockQuic()));
        toggleRow(card,R.drawable.ic_nav_usage,"Gaming Mode (Low Latency)","Optimizes packet MTU (1280), enables TCP Fast Open, disables Mux queueing, and minimizes bufferbloat for online gaming.",
                settings.gaming(),v->settings.gaming(!settings.gaming()));
        LinearLayout chain=card();
        toggleRow(chain,R.drawable.ic_nav_configs,"Double VPN (Chain Proxy)","Chains your connection through a second exit node for double-hop encryption and anonymity.",
                settings.doubleVpn(),v->{settings.doubleVpn(!settings.doubleVpn());render();});
        if(settings.doubleVpn())navRow(chain,R.drawable.ic_nav_connection,"EXIT SERVER",exitName(),v->chooseExit());
        LinearLayout battery=card();
        toggleRow(battery,R.drawable.ic_nav_settings,"Smart Battery Saver","ANDROID",
                settings.batterySaver(),v->settings.batterySaver(!settings.batterySaver()));
        label(content,"Disconnects VPN when the screen turns off, and automatically reconnects when the screen turns on.",12,theme.muted,false);
    }
    private String exitName(){
        try{
            for(Profile p:profiles)if(p.id().equals(settings.exitProfileId()))return p.name();
        }catch(Exception ignored){}
        return "Disabled";
    }
    private void chooseExit(){
        List<String> names=new ArrayList<>();List<String> ids=new ArrayList<>();
        names.add("Disabled");ids.add("");
        for(Profile p:profiles){names.add(p.name());ids.add(p.id());}
        new AlertDialog.Builder(this).setTitle("Exit server").setItems(names.toArray(new String[0]),(d,n)->{
            settings.exitProfileId(ids.get(n));render();
        }).show();
    }

    private void dnsScreen(){
        section("REMOTE DNS TYPE");
        LinearLayout grid=card();
        String[][] types={{"DoH","Over HTTPS. Most compatible."},{"DoT","TLS on port 853."},{"DoQ","QUIC. Low latency."},{"UDP","Unencrypted. Fastest."}};
        String[] keys={AppSettings.DNS_DOH,AppSettings.DNS_DOT,AppSettings.DNS_DOQ,AppSettings.DNS_UDP};
        for(int n=0;n<types.length;n++){
            final String key=keys[n];
            selectCard(grid,R.drawable.ic_nav_settings,types[n][0],types[n][1],key.equals(settings.dnsType()),v->{settings.dnsType(key);render();});
        }
        section("REMOTE DNS SERVER");
        LinearLayout remote=card();
        dnsServerBox=field(remote,"Remote DNS server",settings.dnsServer());
        LinearLayout presets=row(remote);
        String[][] servers={{"Cloudflare","1.1.1.1"},{"Google","8.8.8.8"},{"Quad9","9.9.9.9"},{"AdGuard","94.140.14.14"}};
        for(String[] server:servers)button(presets,server[0],v->{dnsServerBox.setText(server[1]);settings.dnsServer(server[1]);},false);
        button(remote,"Save server",v->{settings.dnsServer(dnsServerBox.getText().toString().trim());message("Remote DNS saved.");},true);
        section("BOOTSTRAP (DIRECT) DNS");
        LinearLayout bootstrap=card();
        bootstrapBox=field(bootstrap,"Bootstrap (direct) DNS",settings.dnsBootstrap());
        button(bootstrap,"Save bootstrap DNS",v->{settings.dnsBootstrap(bootstrapBox.getText().toString().trim());message("Bootstrap DNS saved.");},true);
        label(content,"Only resolves the config server's name, outside the tunnel. Remote DNS resolves through the proxy; bootstrap DNS resolves over the direct connection.",12,theme.muted,false);
    }

    private void routingScreen(){
        section("PER-APP ROUTING");
        LinearLayout perApp=card();
        selectCard(perApp,R.drawable.ic_nav_connection,"All apps (VPN enabled)","Every app goes through the VPN.",
                AppSettings.ROUTING_ALL.equals(settings.perAppMode()),v->{settings.perAppMode(AppSettings.ROUTING_ALL);render();});
        selectCard(perApp,R.drawable.ic_nav_configs,"Use VPN for these apps","Other apps connect directly.",
                AppSettings.ROUTING_ALLOWED.equals(settings.perAppMode()),v->{settings.perAppMode(AppSettings.ROUTING_ALLOWED);render();});
        selectCard(perApp,R.drawable.ic_nav_settings,"Do not use VPN for these apps","For example, banking apps stay outside the tunnel.",
                AppSettings.ROUTING_DISALLOWED.equals(settings.perAppMode()),v->{settings.perAppMode(AppSettings.ROUTING_DISALLOWED);render();});
        if(!AppSettings.ROUTING_ALL.equals(settings.perAppMode())){
            boolean allowed=AppSettings.ROUTING_ALLOWED.equals(settings.perAppMode());
            navRow(perApp,R.drawable.ic_nav_configs,"Choose apps",settings.appList(allowed).size()+" selected",v->chooseApps(allowed));
        }
        section("NETWORK");
        LinearLayout network=card();
        toggleRow(network,R.drawable.ic_nav_connection,"IPv6","",settings.ipv6(),v->settings.ipv6(!settings.ipv6()));
        toggleRow(network,R.drawable.ic_nav_settings,"Bypass private networks","LAN and link-local traffic stays off the tunnel.",
                settings.bypassPrivate(),v->settings.bypassPrivate(!settings.bypassPrivate()));
        toggleRow(network,R.drawable.ic_nav_configs,"Allow another VPN upstream","ANDROID",
                settings.allowUpstream(),v->settings.allowUpstream(!settings.allowUpstream()));
        label(content,"Android allows one active VPN interface. Upstream mode keeps system DNS and private traffic on the existing connection instead of overriding them.",12,theme.muted,false);
    }
    private void chooseApps(boolean allowed){
        PackageManager manager=getPackageManager();
        List<ApplicationInfo> installed=manager.getInstalledApplications(0);
        List<ApplicationInfo> apps=new ArrayList<>();
        for(ApplicationInfo info:installed)if((info.flags&ApplicationInfo.FLAG_SYSTEM)==0)apps.add(info);
        apps.sort((a,b)->String.valueOf(manager.getApplicationLabel(a)).compareToIgnoreCase(String.valueOf(manager.getApplicationLabel(b))));
        int count=apps.size();
        final boolean[] checked=new boolean[count];final String[] names=new String[count];final String[] ids=new String[count];
        Set<String> selected=settings.appList(allowed);
        for(int n=0;n<count;n++){
            ids[n]=apps.get(n).packageName;names[n]=String.valueOf(manager.getApplicationLabel(apps.get(n)))+"  ·  "+ids[n];checked[n]=selected.contains(ids[n]);
        }
        new AlertDialog.Builder(this).setTitle(allowed?"Apps allowed to use VPN":"Apps excluded from VPN")
                .setMultiChoiceItems(names,checked,(d,n,v)->checked[n]=v)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(d,w)->{
                    Set<String> next=new LinkedHashSet<>();for(int n=0;n<count;n++)if(checked[n])next.add(ids[n]);
                    settings.appList(allowed,next);render();message("Per-app routing saved.");
                }).show();
    }

    private void hotspotScreen(){
        LinearLayout info=card();info.setBackground(shape(mix(theme.card,theme.accent,0.14f),accentBorder()));
        boolean sharing=settings.shareVpnHotspot()&&TunnelService.active;
        label(info,sharing?"PROXY SHARING IS ACTIVE":"PROXY SHARING IS READY",11,sharing?theme.positive:theme.muted,true);
        label(info,"ENTER AS A PROXY ON THE OTHER DEVICE",10,theme.muted,true);
        String address=localAddress();
        label(info,"On this phone's hotspot or Wi-Fi, use proxy "+address+":"+settings.proxyPort()+" (HTTP / SOCKS5).",13,theme.text,false);
        button(info,"Copy address",v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Proxy address",address+":"+settings.proxyPort()));
            message("Proxy address copied.");
        },false);
        LinearLayout share=card();
        toggleRow(share,R.drawable.ic_nav_connection,"Share VPN over hotspot","Devices on your hotspot use this VPN. Pick how below.",
                settings.shareVpnHotspot(),v->settings.shareVpnHotspot(!settings.shareVpnHotspot()));
        portBox=field(share,"Proxy port (HTTP / SOCKS5)",String.valueOf(settings.proxyPort()));portBox.setInputType(InputType.TYPE_CLASS_NUMBER);
        button(share,"Save port",v->{
            try{
                int value=Integer.parseInt(portBox.getText().toString());
                if(value<1024||value>65535)throw new NumberFormatException();
                settings.proxyPort(value);message("Proxy port saved.");
            }catch(Exception e){message("Enter a port between 1024 and 65535.");}
        },true);
        label(content,"Only share these credentials with trusted devices. Client apps that ignore the system proxy and QUIC/UDP traffic may bypass it. The Sharing tab at the bottom carries the address, the port and step-by-step instructions for the other device.",12,theme.muted,false);
        section("SHARING METHOD");
        LinearLayout method=card();
        selectCard(method,R.drawable.ic_nav_configs,"Proxy","Devices set this phone as their proxy, or pair with SNI Proxy. Works on every phone.",
                AppSettings.SHARE_PROXY.equals(settings.shareMethod()),v->{settings.shareMethod(AppSettings.SHARE_PROXY);render();});
        boolean root=SharingMethods.rootAvailable();
        selectCard(method,R.drawable.ic_nav_settings,"Root  ROOT",
                root?"Root detected. Transparent forwarding requires a TUN-capable forwarder; this build uses the proxy method.":"Root is not available on this device.",
                false,null);
        boolean shizuku=SharingMethods.shizukuInstalled(this);
        selectCard(method,R.drawable.ic_nav_configs,"Shizuku  ANDROID 11+",
                shizuku?"Shizuku is installed. It cannot forward hotspot clients without a transparent proxy in this build.":"Shizuku is not installed. Install it from Google Play or GitHub, start it, then come back.",
                false,null);
        section("SECURITY");
        LinearLayout security=card();
        toggleRow(security,R.drawable.ic_nav_settings,"Proxy authentication","Require a username and password from connecting devices.",
                settings.proxyAuth(),v->{settings.proxyAuth(!settings.proxyAuth());render();});
        if(settings.proxyAuth()){
            userBox=field(security,"Username",settings.proxyUser());
            passBox=field(security,"Password",settings.proxyPassword());
            button(security,"Save credentials",v->{settings.proxyUser(userBox.getText().toString());settings.proxyPassword(passBox.getText().toString());message("Proxy credentials saved.");},true);
        }
        if(!settings.proxyAuth())label(content,"Authentication is off; anyone who can reach this phone on the local network can use the proxy.",12,theme.warning,false);
        section("SCOPE");
        LinearLayout scope=card();
        toggleRow(scope,R.drawable.ic_nav_connection,"Share on Local Network (LAN / Wi-Fi)","Allows other devices on the same Wi-Fi network to use the proxy even when mobile hotspot is off.",
                settings.shareLan(),v->settings.shareLan(!settings.shareLan()));
    }

    private void appearanceScreen(){
        section("APPEARANCE");
        LinearLayout mode=card();
        label(mode,"System / Light / Dark",11,theme.muted,false);
        segmented(mode,new String[]{"System","Light","Dark"},new String[]{AppSettings.THEME_SYSTEM,AppSettings.THEME_LIGHT,AppSettings.THEME_DARK},
                settings.theme(),v->{settings.theme((String)v.getTag());render();});
        navRow(mode,R.drawable.ic_nav_configs,"Themes",capitalize(settings.palette()),v->go(S_THEMES));
        navRow(mode,R.drawable.ic_nav_settings,"Language",settings.language(),v->go(S_LANGUAGE));
    }
    private void themesScreen(){
        section("PALETTE");
        LinearLayout palettes=card();
        for(String name:Theme.PALETTES){
            final String chosen=name;
            boolean selected=name.equals(settings.palette());
            LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(dp(12),dp(10),dp(12),dp(10));item.setMinimumHeight(dp(54));
            item.setBackground(shape(selected?mix(theme.card,theme.accent,0.14f):theme.card,selected?accentBorder():theme.border));
            View dot=new View(this);
            GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(Theme.preview(name));
            dot.setBackground(circle);
            item.addView(dot,new LinearLayout.LayoutParams(dp(26),dp(26)));
            TextView text=new TextView(this);text.setText(name);text.setTextSize(15);text.setTextColor(selected?theme.accent:theme.text);
            text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));text.setPadding(dp(12),0,0,0);
            item.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            if(selected){ImageView check=new ImageView(this);check.setImageResource(R.drawable.ic_check);check.setColorFilter(theme.accent);
                item.addView(check,new LinearLayout.LayoutParams(dp(22),dp(22)));}
            item.setOnClickListener(v->{settings.palette(chosen);render();});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(3),0,dp(3));palettes.addView(item,p);
        }
    }
    private void languageScreen(){
        section("LANGUAGE");
        LinearLayout card=card();
        String current=Locale.getDefault().getDisplayLanguage(Locale.getDefault());
        selectCard(card,R.drawable.ic_nav_settings,"System default",current+" (follows the device language)",true,v->openLanguageSettings());
        button(card,"Change app language",v->openLanguageSettings(),true);
        label(content,"Opens Android's per-app language settings. Translations come from the system resources bundled with the app.",12,theme.muted,false);
    }
    private void openLanguageSettings(){
        try{
            if(Build.VERSION.SDK_INT>=33)
                startActivity(new Intent(Settings.ACTION_APP_LOCALE_SETTINGS).setData(Uri.parse("package:"+getPackageName())));
            else startActivity(new Intent(Settings.ACTION_LOCALE_SETTINGS));
        }catch(Exception e){message("Language settings are not available on this device.");}
    }

    private void diagnosticsScreen(){
        LinearLayout summary=card();label(summary,"LIVE CONNECTION",10,theme.accent,true);
        statusText=label(summary,TunnelService.status,15,theme.text,true);
        LinearLayout routing=card();
        label(routing,"ROUTING CHECK",10,theme.accent,true);
        label(routing,"Compares the public address seen through the tunnel with this phone's direct address.",12,theme.muted,false);
        exitIpText=label(routing,"Through tunnel: not checked",13,theme.text,false);
        directIpText=label(routing,"Direct: not checked",13,theme.muted,false);
        routingVerdict=label(routing,"",13,theme.muted,true);
        button(routing,"Check routing",v->checkRouting(),true);
        button(content,"Test selected server TCP",v->{
            try{test(settings.apply(store.current()));}catch(Exception e){message("Select a server first.");}
        },false);
        button(content,"Verify active tunnel",v->verify(),false);
        button(content,"Reconnect now",v->prepare(true),false);
        button(content,"Open Activity",v->go(S_ACTIVITY),false);
        label(content,"If TLS fails with a custom SNI, check the certificate verification name or a trusted leaf certificate pin in Configs → Edit. Proxy verification requires HTTPS plus a tunneled DNS answer. It does not certify every app route. Activity separates TLS, DNS and packet-forwarder failures.",13,theme.muted,false);
    }
    /** Measures the public address through the tunnel and directly, then compares them. */
    private void checkRouting(){
        if(!TunnelService.active){message("Connect first.");return;}
        routingVerdict.setText("Checking…");routingVerdict.setTextColor(theme.muted);
        int port=TunnelService.localPort;
        new Thread(()->{
            String direct=null,exit=null;
            try{direct=Probe.directIp(settings.timeout());}catch(Exception ignored){}
            try{exit=port>0?Probe.exitIp(port,settings.timeout()):null;}catch(Exception ignored){}
            final String d=direct,x=exit;
            handler.post(()->{
                if(directIpText==null)return;
                directIpText.setText("Direct (this phone): "+(d==null?"unavailable":d));
                exitIpText.setText("Through tunnel: "+(x==null?"unavailable":x));
                if(x==null)routingVerdict.setText("Could not measure the tunnel exit.");
                else if(d!=null&&d.equals(x))routingVerdict.setText("Same address · traffic is NOT going through the tunnel");
                else routingVerdict.setText("Different addresses · traffic IS going through the tunnel");
                routingVerdict.setTextColor(x!=null&&(d==null||!d.equals(x))?theme.positive:theme.warning);
            });
        },"routing-check").start();
    }
    private void activityScreen(){
        LinearLayout actions=row(content);
        button(actions,"Copy logs",v->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("SNI Tunnel events",Events.text()));message("Redacted events copied.");},false);
        button(actions,"Clear",v->{Events.clear();refreshStatus();},false);
        LinearLayout logCard=card();
        TextView logs=label(logCard,Events.text(),12,theme.muted,false);logs.setTypeface(Typeface.MONOSPACE);logs.setTextIsSelectable(true);
        label(content,"UUIDs and server links are hidden from these events.",12,theme.muted,false);
    }
    private void sniScreen(){
        label(content,"SNI profiles override TLS SNI independently of the server address and WebSocket Host.",14,theme.muted,false);
        LinearLayout actions=row(content);
        button(actions,"Original SNI",v->{settings.prefs.edit().remove("selectedSni").apply();render();},false);
        button(actions,"+ Add profile",v->editSni(null),true);
        JSONArray list=settings.sniProfiles();
        for(int n=0;n<list.length();n++){
            JSONObject p=list.optJSONObject(n);if(p==null)continue;
            LinearLayout item=card();
            label(item,(p.optString("id").equals(settings.prefs.getString("selectedSni",""))?"●  ":"")+p.optString("name"),17,theme.text,true);
            label(item,p.optString("sni"),14,theme.muted,false);
            LinearLayout row=row(item);
            button(row,"Use",v->{settings.prefs.edit().putString("selectedSni",p.optString("id")).apply();render();},true);
            button(row,"Edit",v->editSni(p),false);
            button(row,"Delete",v->{try{
                JSONArray next=new JSONArray();
                for(int j=0;j<list.length();j++)if(!list.getJSONObject(j).optString("id").equals(p.optString("id")))next.put(list.getJSONObject(j));
                settings.saveSni(next);render();
            }catch(Exception e){message("Could not save SNI profiles.");}},false);
        }
        label(content,"SNI changes apply on the next Connect or Reconnect.",13,theme.muted,false);
    }

    // ------------------------------------------------------------------ existing flows
    private void edit(Profile existing){
        if(TunnelService.active){message("Disconnect before editing a server.");return;}
        ScrollView pane=new ScrollView(this);LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(16),dp(10),dp(16),dp(10));pane.addView(form);
        JSONObject old=existing==null?new JSONObject():existing.value;
        EditText name=field(form,"Name",old.optString("ps"));EditText address=field(form,"Dial address",old.optString("add"));
        EditText portField=field(form,"Port",old.optString("port","443"));portField.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText uuid=field(form,"VMess UUID",old.optString("id"));
        Spinner net=spinner(form,new String[]{"tcp","ws","grpc"});net.setSelection(Math.max(0,Arrays.asList("tcp","ws","grpc").indexOf(old.optString("net","tcp"))));
        CheckBox tls=check(form,"TLS",old.optString("tls").equals("tls"));
        CheckBox insecure=check(form,"Allow insecure",old.optBoolean("allowInsecure",false));
        label(form,"Skip certificate identity verification for this server. Use only when required by your server.",12,theme.muted,false);
        insecure.setEnabled(tls.isChecked());tls.setOnCheckedChangeListener((view,enabled)->insecure.setEnabled(enabled));
        EditText sni=field(form,"TLS SNI",old.optString("sni"));EditText host=field(form,"WebSocket Host",old.optString("host"));
        EditText path=field(form,"WebSocket path / gRPC service",old.optString("path","/"));
        EditText verifyName=field(form,"Certificate verification name (optional)",old.optString("verifyPeerCertByName"));
        EditText pin=field(form,"Trusted certificate SHA256 pin (optional)",old.optString("pinnedPeerCertSha256"));
        EditText alpn=field(form,"ALPN (comma separated, optional)",old.optString("alpn"));
        EditText fingerprint=field(form,"TLS fingerprint (optional)",old.optString("fp"));
        Spinner encryption=spinner(form,new String[]{"auto","aes-128-gcm","chacha20-poly1305","none","zero"});
        encryption.setSelection(Math.max(0,Arrays.asList("auto","aes-128-gcm","chacha20-poly1305","none","zero").indexOf(old.optString("scy","auto"))));
        CheckBox mux=check(form,"Multiplexing",old.optBoolean("mux",false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(existing==null?"Add server":"Edit server")
                .setView(pane).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            JSONObject data=new JSONObject(old.toString())
                    .put("ps",name.getText().toString().trim()).put("add",address.getText().toString().trim())
                    .put("port",Integer.parseInt(portField.getText().toString())).put("id",uuid.getText().toString().trim())
                    .put("net",net.getSelectedItem().toString()).put("tls",tls.isChecked()?"tls":"")
                    .put("sni",sni.getText().toString().trim()).put("host",host.getText().toString().trim())
                    .put("path",path.getText().toString()).put("verifyPeerCertByName",verifyName.getText().toString().trim())
                    .put("pinnedPeerCertSha256",pin.getText().toString().trim()).put("alpn",alpn.getText().toString().trim())
                    .put("fp",fingerprint.getText().toString().trim()).put("scy",encryption.getSelectedItem().toString())
                    .put("mux",mux.isChecked()).put("allowInsecure",insecure.isChecked());
            Profile changed=new Profile(data);changed.validateForSave();
            List<Profile> candidate=new ArrayList<>();
            for(Profile p:profiles)candidate.add(existing!=null&&p.id().equals(existing.id())?changed:p);
            if(existing==null)candidate.add(changed);
            store.save(candidate);if(profiles.isEmpty())store.select(changed.id());
            load();dialog.dismiss();render();message("Server saved.");
        }catch(Exception e){Toast.makeText(this,Events.clean(e.getMessage()),Toast.LENGTH_LONG).show();}});
    }
    private void editSni(JSONObject previous){
        LinearLayout form=new LinearLayout(this);form.setPadding(dp(18),dp(8),dp(18),dp(8));form.setOrientation(LinearLayout.VERTICAL);
        EditText name=field(form,"Name",previous==null?"":previous.optString("name"));
        EditText host=field(form,"TLS SNI",previous==null?"":previous.optString("sni"));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("SNI profile").setView(form)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{try{
            String sni=host.getText().toString().trim();
            if(sni.isEmpty()||sni.contains("/")||sni.matches(".*\\s.*"))throw new Exception("Enter a valid SNI hostname");
            JSONObject changed=new JSONObject().put("id",previous==null?UUID.randomUUID().toString():previous.getString("id"))
                    .put("name",name.getText().toString().trim()).put("sni",sni);
            JSONArray next=new JSONArray();JSONArray old=settings.sniProfiles();
            for(int n=0;n<old.length();n++){
                JSONObject p=old.getJSONObject(n);
                next.put(previous!=null&&p.getString("id").equals(previous.getString("id"))?changed:p);
            }
            if(previous==null)next.put(changed);settings.saveSni(next);dialog.dismiss();render();
        }catch(Exception e){Toast.makeText(this,Events.clean(e.getMessage()),Toast.LENGTH_LONG).show();}});
    }
    private void duplicate(Profile source){try{
        Profile p=new Profile(source.value);p.value.put("localId",UUID.randomUUID().toString()).put("ps",source.name()+" (copy)");
        List<Profile> candidate=new ArrayList<>(profiles);candidate.add(p);store.save(candidate);load();render();message("Profile duplicated.");
    }catch(Exception e){message("Could not duplicate profile.");}}
    private void export(Profile p){
        new AlertDialog.Builder(this).setTitle("Copy server credentials?").setMessage("The VMess link includes account credentials. Keep it private.")
                .setNegativeButton("Cancel",null).setPositiveButton("Copy",(d,w)->{
                    String link="vmess://"+Base64.getEncoder().encodeToString(p.value.toString().getBytes(StandardCharsets.UTF_8));
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("VMess server",link));
                    message("Server link copied.");
                }).show();
    }
    private void delete(Profile p){
        if(TunnelService.active){message("Disconnect before deleting a server.");return;}
        new AlertDialog.Builder(this).setTitle("Delete "+p.name()+"?").setNegativeButton("Cancel",null)
                .setPositiveButton("Delete",(d,w)->{try{
                    List<Profile> candidate=new ArrayList<>();
                    for(Profile old:profiles)if(!old.id().equals(p.id()))candidate.add(old);
                    store.save(candidate);
                    if(p.id().equals(store.selected()))store.select(candidate.isEmpty()?"":candidate.get(0).id());
                    load();render();
                }catch(Exception e){message("Could not delete server. Saved data was retained.");}}).show();
    }
    private void test(Profile p){
        message("Testing TCP…");
        new Thread(()->{
            long began=System.nanoTime();
            try(Socket socket=new Socket()){
                socket.connect(new InetSocketAddress(p.value.getString("add"),p.value.getInt("port")),settings.timeout()*1000);
                long ms=(System.nanoTime()-began)/1000000;
                handler.post(()->{latencies.put(p.id(),ms);if(S_CONFIGS.equals(screen))serverRows();message("TCP "+ms+" ms. This does not verify VMess/TLS forwarding.");});
            }catch(Exception e){handler.post(()->message("TCP failed: "+Events.clean(e.getMessage())));}
        },"server-test").start();
    }
    private void prepare(boolean reconnect){
        if(TunnelService.active){
            if(reconnect)startService(new Intent(this,TunnelService.class).setAction("RECONNECT"));
            else message("Connection already active. Use Reconnect or Disconnect.");return;
        }
        try{settings.apply(store.current());}catch(Exception e){message("Import and select a server first.");return;}
        String auto=settings.autoSelect();
        List<Profile> candidates=new ArrayList<>(profiles);
        if(AppSettings.AUTO_FAVORITES.equals(auto))candidates.removeIf(p->!p.value.optBoolean("favorite",false));
        if(AppSettings.AUTO_OFF.equals(auto)||candidates.isEmpty()){
            if(!AppSettings.AUTO_OFF.equals(auto))message("No favorite servers yet. Star a server in Configs.");
            requestVpnOrConnect();return;
        }
        message("Testing servers to pick the fastest…");
        new Thread(()->{
            final Profile best=fastest(candidates);
            handler.post(()->{
                if(best==null){message("No server responded to the TCP test.");return;}
                store.select(best.id());message("Auto-selected "+best.name());
                requestVpnOrConnect();
            });
        },"auto-select").start();
    }
    private void requestVpnOrConnect(){
        Intent permission=VpnService.prepare(this);
        if(AppSettings.MODE_PROXY.equals(settings.connectionMode())||permission==null)connect();
        else startActivityForResult(permission,11);
    }
    private Profile fastest(List<Profile> candidates){
        Profile best=null;long bestLatency=Long.MAX_VALUE;
        for(Profile p:candidates){
            long began=System.nanoTime();
            try(Socket socket=new Socket()){
                socket.connect(new InetSocketAddress(p.value.getString("add"),p.value.getInt("port")),settings.timeout()*1000);
                long ms=(System.nanoTime()-began)/1000000;latencies.put(p.id(),ms);
                if(ms<bestLatency){bestLatency=ms;best=p;}
            }catch(Exception ignored){}
        }
        return best;
    }
    private void connect(){startForegroundService(new Intent(this,TunnelService.class).setAction("CONNECT"));}
    private void stop(){if(TunnelService.active)startService(new Intent(this,TunnelService.class).setAction("STOP"));}
    private void verify(){if(!TunnelService.active){message("Connect first.");return;}TunnelService.verifyRequested=true;message("Traffic verification requested.");}
    private void load(){
        try{
            profiles=store.load();readable=true;
            // Repair ids shared by old imports so exactly one card is selected.
            if(ProfileDuplicates.ensureUniqueIds(profiles))store.save(profiles);
        }catch(Exception e){readable=false;Events.add("Encrypted profile load failed; existing data retained");}
    }
    private String selectedName(){try{return store.current().name();}catch(Exception e){return "No server selected";}}
    private String selectedId(){try{return store.current().id();}catch(Exception e){return "";}}
    private void importText(String raw){
        if(!readable){message("Saved profiles could not be decrypted. Existing data was retained.");return;}
        try{
            List<Profile> parsed=Profile.parse(raw),fresh=new ArrayList<>();
            for(Profile p:parsed){
                boolean duplicate=false;
                for(Profile old:profiles)if(ProfileDuplicates.same(old,p)){duplicate=true;break;}
                for(Profile old:fresh)if(ProfileDuplicates.same(old,p)){duplicate=true;break;}
                if(!duplicate)fresh.add(p);
            }
            int skipped=parsed.size()-fresh.size();
            if(fresh.isEmpty()){message("All "+parsed.size()+" server(s) already exist. Nothing added.");return;}
            List<Profile> candidate=new ArrayList<>(profiles);candidate.addAll(fresh);
            store.save(candidate);if(profiles.isEmpty())store.select(fresh.get(0).id());
            load();query="";render();
            message("Added "+fresh.size()+" server(s)"+(skipped>0?" ("+skipped+" duplicate(s) skipped)":"")+"; "+candidate.size()+" saved.");
        }catch(Exception e){message("Import failed: "+Events.clean(e.getMessage())+". Nothing was replaced.");}
    }
    private void clipboard(){
        ClipboardManager c=getSystemService(ClipboardManager.class);
        if(!c.hasPrimaryClip()||c.getPrimaryClip()==null){message("Clipboard is empty.");return;}
        CharSequence text=c.getPrimaryClip().getItemAt(0).coerceToText(this);
        if(text!=null)importText(text.toString());
    }
    private void file(){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),12);}catch(Exception e){message("No file picker is installed. Paste a link instead.");}}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==11){if(result==RESULT_OK)connect();else message("VPN permission was not granted.");}
        if(request==12&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            final android.net.Uri uri=data.getData();
            new Thread(()->{
                try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(in==null)throw new Exception();
                    byte[] buffer=new byte[4096];int n;
                    while((n=in.read(buffer))!=-1){if(out.size()+n>1024*1024)throw new Exception();out.write(buffer,0,n);}
                    String raw=new String(out.toByteArray(),StandardCharsets.UTF_8);handler.post(()->importText(raw));
                }catch(Exception e){handler.post(()->message("Could not read UTF-8 file smaller than 1 MB."));}
            },"profile-import").start();
        }
    }

    // ------------------------------------------------------------------ status
    private void refreshStatus(){
        try{
            if(statusText!=null){statusText.setText(TunnelService.status);statusText.setTextColor(TunnelService.verified?theme.positive:TunnelService.active?theme.warning:theme.muted);}
            if(connectAction!=null)connectAction.setText(TunnelService.active?(TunnelService.verified?"Disconnect":"Connecting…"):"Connect");
            if(connectProgress!=null)connectProgress.setVisibility(TunnelService.active&&!TunnelService.verified?View.VISIBLE:View.GONE);
            if(heroState!=null){
                heroState.setText(TunnelService.verified?"● Connected":TunnelService.active?"● Connecting…":"● Disconnected");
                heroState.setTextColor(TunnelService.verified?theme.positive:TunnelService.active?theme.warning:theme.muted);
                boolean connecting=TunnelService.active&&!TunnelService.verified;
                if(connecting&&pulse==null){
                    pulse=android.animation.ObjectAnimator.ofFloat(heroState,"alpha",1f,0.45f);
                    pulse.setDuration(650);pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                    pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);pulse.start();
                }else if(!connecting&&pulse!=null){
                    pulse.cancel();pulse=null;heroState.setAlpha(1f);
                }
            }
            if(serverTitle!=null)serverTitle.setText(TunnelService.active?TunnelService.serverName:selectedName());
            if(serverPing!=null){
                Long measured=latencies.get(selectedId());
                serverPing.setText(TunnelService.active
                        ?(TunnelService.latency<0?"HTTPS latency: not measured yet":"HTTPS latency: "+TunnelService.latency+" ms")
                        :(measured==null?"TCP ping: not tested":measured<0?"TCP ping: unreachable":"TCP ping: "+measured+" ms"));
            }
            if(lastEventText!=null)lastEventText.setText(lastEvent());
            if(downValue!=null){
                downValue.setText(bytes(TunnelService.downloadRate)+"/s");upValue.setText(bytes(TunnelService.uploadRate)+"/s");
                long seconds=TunnelService.connectedAt==0?0:Math.max(0,(System.currentTimeMillis()-TunnelService.connectedAt)/1000);
                sessionValue.setText(String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60));
                latencyValue.setText(TunnelService.latency<0?"Not measured":TunnelService.latency+" ms");
            }
            if(usageTotal!=null){long[] totals=usage.last30Days();usageTotal.setText(bytes(totals[0]+totals[1]));}
        }catch(Exception ignored){}
    }
    private void message(String value){
        if(feedback!=null)feedback.setText(value);else Toast.makeText(this,value,Toast.LENGTH_LONG).show();
    }
    private void section(String value){label(content,value.toUpperCase(Locale.US),10,theme.muted,true);space(content,2);}

    // ------------------------------------------------------------------ view helpers
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView label(LinearLayout parent,String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(0,dp(3),0,dp(3));
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        parent.addView(v);return v;
    }
    private EditText input(LinearLayout parent,String hint,boolean multi){
        EditText v=new EditText(this);v.setHint(hint);v.setTextColor(theme.text);v.setHintTextColor(theme.muted);
        v.setTextSize(14);v.setId(View.generateViewId());v.setPadding(dp(12),dp(12),dp(12),dp(12));
        v.setBackground(focusDrawable());v.setSingleLine(!multi);
        v.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(4),0,dp(6));parent.addView(v,p);return v;
    }
    private EditText field(LinearLayout parent,String title,String value){label(parent,title,12,theme.muted,false);EditText v=input(parent,title,false);v.setText(value);return v;}
    private CheckBox check(LinearLayout parent,String title,boolean value){
        CheckBox v=new CheckBox(this);v.setText(title);v.setTextColor(theme.text);v.setChecked(value);
        v.setMinHeight(dp(46));v.setButtonTintList(ColorStateList.valueOf(theme.accent));v.setId(View.generateViewId());parent.addView(v);return v;
    }
    private Spinner spinner(LinearLayout parent,String[] values){
        Spinner v=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);v.setAdapter(a);
        v.setMinimumHeight(dp(46));v.setBackground(focusDrawable());v.setId(View.generateViewId());parent.addView(v);return v;
    }
    private LinearLayout row(LinearLayout parent){LinearLayout v=new LinearLayout(this);parent.addView(v);return v;}
    private LinearLayout card(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(16),dp(12),dp(16),dp(12));v.setBackground(shape(theme.card,theme.border));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(5),0,dp(7));contentParent().addView(v,p);return v;
    }
    private LinearLayout contentParent(){return content;}
    private void tagCard(LinearLayout card,String words){card.setTag(words);settingsCards.add(card);}
    private void filterSettings(){
        String needle=settingsQuery.trim().toLowerCase(Locale.US);
        for(LinearLayout card:settingsCards){
            String words=String.valueOf(card.getTag()).toLowerCase(Locale.US);
            card.setVisibility(needle.isEmpty()||words.contains(needle)?View.VISIBLE:View.GONE);
        }
    }
    private void space(LinearLayout parent,int height){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    private Button button(LinearLayout parent,String text,View.OnClickListener action,boolean primary){
        Button v=new Button(this);v.setId(View.generateViewId());v.setText(text);v.setTextSize(tv?14:13);
        v.setAllCaps(false);v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setTextColor(primary?theme.onAccent:theme.text);v.setStateListAnimator(null);
        v.setBackground(ripple(primary?primaryDrawable():focusDrawable()));
        v.setPadding(dp(12),dp(8),dp(12),dp(8));v.setMinWidth(0);v.setMinimumWidth(0);v.setMinHeight(dp(44));
        v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);v.setFocusable(true);v.setOnClickListener(action);
        boolean vertical=parent.getOrientation()==LinearLayout.VERTICAL;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(vertical?-1:0,-2,vertical?0:1);
        p.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(v,p);return v;
    }
    private void navRow(LinearLayout parent,int icon,String title,String subtitle,View.OnClickListener action){
        LinearLayout v=new LinearLayout(parent.getContext());v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(4),dp(9),dp(2),dp(9));v.setMinimumHeight(dp(56));
        v.setBackground(ripple(rowDrawable()));v.setId(View.generateViewId());v.setFocusable(true);v.setOnClickListener(action);
        ImageView image=iconView(icon);v.addView(image,new LinearLayout.LayoutParams(dp(30),dp(30)));
        LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);text.setPadding(dp(10),0,dp(6),0);
        label(text,title,15,theme.text,true);if(!subtitle.isEmpty())label(text,subtitle,12,theme.muted,false);
        v.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        ImageView chevron=new ImageView(this);chevron.setImageResource(R.drawable.ic_chevron);chevron.setColorFilter(theme.muted);
        v.addView(chevron,new LinearLayout.LayoutParams(dp(18),dp(18)));
        parent.addView(v);
    }
    private void toggleRow(LinearLayout parent,int icon,String title,String subtitle,boolean checked,View.OnClickListener action){
        LinearLayout v=new LinearLayout(parent.getContext());v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(4),dp(8),dp(2),dp(8));v.setMinimumHeight(dp(60));
        v.setBackground(ripple(rowDrawable()));v.setId(View.generateViewId());v.setFocusable(true);
        v.addView(iconView(icon),new LinearLayout.LayoutParams(dp(30),dp(30)));
        LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);text.setPadding(dp(10),0,dp(8),0);
        label(text,title,15,theme.text,true);
        if(!subtitle.isEmpty())label(text,subtitle,12,theme.muted,false);
        v.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        Switch toggle=new Switch(this);toggle.setChecked(checked);
        toggle.getThumbDrawable().setTintList(ColorStateList.valueOf(theme.accent));
        toggle.getTrackDrawable().setTintList(ColorStateList.valueOf(mix(theme.track,theme.accent,checked?0.55f:0f)));
        v.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
        // Run the real action, then rebuild so the toggle always shows its new state.
        View.OnClickListener click=view->{action.onClick(view);render();};
        v.setOnClickListener(click);
        toggle.setClickable(true);toggle.setOnClickListener(click);
        parent.addView(v);
    }
    private void selectCard(LinearLayout parent,int icon,String title,String subtitle,boolean selected,View.OnClickListener action){
        LinearLayout v=new LinearLayout(parent.getContext());v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(12),dp(10),dp(12),dp(10));v.setMinimumHeight(dp(58));
        GradientDrawable d=shape(selected?mix(theme.card,theme.accent,0.14f):theme.card,selected?accentBorder():theme.border);
        v.setBackground(ripple(d));v.setId(View.generateViewId());v.setFocusable(action!=null);v.setClickable(action!=null);
        if(action!=null)v.setOnClickListener(action);
        v.addView(iconView(icon),new LinearLayout.LayoutParams(dp(30),dp(30)));
        LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);text.setPadding(dp(12),0,dp(6),0);
        label(text,title,15,selected?theme.accent:(action==null?theme.muted:theme.text),true);
        if(!subtitle.isEmpty())label(text,subtitle,12,theme.muted,false);
        v.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        if(selected){ImageView check=new ImageView(this);check.setImageResource(R.drawable.ic_check);check.setColorFilter(theme.accent);
            v.addView(check,new LinearLayout.LayoutParams(dp(22),dp(22)));}
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(3),0,dp(3));parent.addView(v,p);
    }
    private void segmented(LinearLayout parent,String[] labels,String[] values,String selected,View.OnClickListener action){
        LinearLayout group=new LinearLayout(this);group.setBackground(shape(theme.track,theme.border));
        group.setPadding(dp(2),dp(2),dp(2),dp(2));
        for(int n=0;n<labels.length;n++){
            final String value=values[n];Button b=new Button(this);b.setText(labels[n]);b.setTextSize(12);b.setAllCaps(false);
            b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setStateListAnimator(null);
            b.setTextColor(value.equals(selected)?theme.text:theme.muted);
            b.setBackground(value.equals(selected)?primaryDrawable():new ColorDrawable(Color.TRANSPARENT));
            b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(10),dp(6),dp(10),dp(6));b.setTag(value);b.setOnClickListener(v->action.onClick(v));
            group.addView(b,new LinearLayout.LayoutParams(0,dp(38),1));
        }
        parent.addView(group,new LinearLayout.LayoutParams(-1,-2));
    }
    private ImageView iconView(int resource){
        ImageView v=new ImageView(this);v.setImageResource(resource);v.setColorFilter(theme.accent);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;
    }
    private Drawable ripple(Drawable base){
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(theme.accent,0x33)),base,null);
    }
    private GradientDrawable shape(int color,int border){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));d.setStroke(dp(1),border);return d;
    }
    private int accentBorder(){return withAlpha(theme.accent,0x88);}
    private int withAlpha(int color,int alpha){return (alpha<<24)|(color&0xffffff);}
    private int mix(int a,int b,float ratio){
        int ar=Color.red(a),ag=Color.green(a),ab=Color.blue(a),br=Color.red(b),bg=Color.green(b),bb=Color.blue(b);
        return Color.rgb(Math.round(ar+(br-ar)*ratio),Math.round(ag+(bg-ag)*ratio),Math.round(ab+(bb-ab)*ratio));
    }
    private Drawable focusDrawable(){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},shape(mix(theme.card,theme.accent,0.18f),accentBorder()));
        d.addState(new int[]{android.R.attr.state_pressed},shape(mix(theme.card,theme.accent,0.22f),accentBorder()));
        d.addState(new int[]{android.R.attr.state_selected},shape(mix(theme.card,theme.accent,0.12f),accentBorder()));
        d.addState(new int[]{},shape(theme.card,theme.border));return d;
    }
    /** Flat row inside a card: transparent until focused or pressed. */
    private Drawable rowDrawable(){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},shape(theme.accentSoft,accentBorder()));
        d.addState(new int[]{android.R.attr.state_pressed},shape(mix(theme.card,theme.accent,0.16f),accentBorder()));
        d.addState(new int[]{android.R.attr.state_selected},shape(theme.accentSoft,accentBorder()));
        d.addState(new int[]{},new ColorDrawable(Color.TRANSPARENT));
        return d;
    }
    private Drawable primaryDrawable(){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},shape(lighten(theme.accent),theme.accent));
        d.addState(new int[]{android.R.attr.state_pressed},shape(mix(theme.accent,Color.BLACK,0.2f),theme.accent));
        d.addState(new int[]{},shape(theme.accent,theme.accent));return d;
    }
    private int lighten(int color){return Color.rgb(Math.min(255,Color.red(color)+30),Math.min(255,Color.green(color)+30),Math.min(255,Color.blue(color)+30));}
    private View firstFocusable(View view){
        if(view.isFocusable())return view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View found=firstFocusable(group.getChildAt(i));if(found!=null)return found;
            }
        }
        return null;
    }
    private static String bytes(long n){
        return n<1024?n+" B":n<1048576?String.format(Locale.US,"%.1f KB",n/1024.0):String.format(Locale.US,"%.1f MB",n/1048576.0);
    }
}
