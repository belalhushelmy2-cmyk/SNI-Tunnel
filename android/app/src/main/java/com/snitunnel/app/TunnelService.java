package com.snitunnel.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.net.TrafficStats;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.*;
import hev.htproxy.TProxyService;

public final class TunnelService extends VpnService {
    public static volatile String status="Disconnected";
    public static volatile boolean active=false,verified=false,verifyRequested=false,batteryPaused=false;
    public static volatile long latency=-1,uploaded=0,downloaded=0,uploadRate=0,downloadRate=0,connectedAt=0;
    public static volatile String serverName="No active server";
    public static volatile int localPort=0;
    private final TrafficMeter trafficMeter=new TrafficMeter();
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private UsageStore usage;
    private long pendingUp,pendingDown,lastUsageFlush;
    private long proxyBaseRx,proxyBaseTx,proxyLastRx,proxyLastTx,proxyLastAt;
    private String lastNotificationText="";
    private volatile boolean stopping=true;
    private boolean recoveryExhausted,screenReceiverRegistered;
    private PowerManager.WakeLock cpuWakeLock;
    private Process core;
    private ParcelFileDescriptor tun;
    private ScheduledFuture<?> monitor;
    private int port,failures,retries,foregroundTicks;
    private long lastCheck,firstFailure,lastUploaded,lastDownloaded;
    private File config;
    private Profile profile;
    private AppSettings settings;
    private TunnelOptions options;
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!optionsEqual(settings.tunnelOptions(),options))return;
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction())&&active&&!stopping){
                batteryPaused=true;stopping=true;worker.execute(()->finish("Paused · screen off"));
            }else if(Intent.ACTION_SCREEN_ON.equals(intent.getAction())&&batteryPaused&&!active){
                batteryPaused=false;startService(new Intent(context,TunnelService.class).setAction("CONNECT"));
            }
        }
    };

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null&&"STOP".equals(intent.getAction())){
            batteryPaused=false;stopping=true;worker.execute(()->finish("Disconnected"));return START_NOT_STICKY;
        }
        if(intent!=null&&"RECONNECT".equals(intent.getAction())&&active){
            worker.execute(()->recover(true));return START_NOT_STICKY;
        }
        if(active)return START_NOT_STICKY;
        Events.beginAttempt();stopping=false;active=true;verified=false;recoveryExhausted=false;
        usage=new UsageStore(this);
        settings=new AppSettings(this);loadOptions();
        update("Preparing connection…");
        try{foreground();acquireCpuWakeLock();registerScreenReceiver();}
        catch(Exception e){finish("VPN service failed: "+Events.clean(e.getMessage()));return START_NOT_STICKY;}
        worker.execute(this::connect);return START_NOT_STICKY;
    }
    private void loadOptions(){
        options=settings.tunnelOptions();
        if(options.doubleVpn&&!options.exitProfileId.isEmpty()){
            try{for(Profile candidate:new ProfileStore(this).load())
                if(candidate.id().equals(options.exitProfileId))options.exitProfile=candidate.value;}
            catch(Exception ignored){}
        }
    }

    private static boolean optionsEqual(TunnelOptions a,TunnelOptions b){
        return a.batterySaver==b.batterySaver&&a.dnsType.equals(b.dnsType)&&a.proxyPort==b.proxyPort;
    }
    @SuppressLint("WakelockTimeout")
    private synchronized void acquireCpuWakeLock(){
        if(cpuWakeLock==null){
            PowerManager manager=getSystemService(PowerManager.class);
            if(manager==null)throw new IllegalStateException("CPU power service unavailable");
            cpuWakeLock=manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,getPackageName()+":TunnelCpu");
            cpuWakeLock.setReferenceCounted(false);
        }
        if(!cpuWakeLock.isHeld())cpuWakeLock.acquire();
    }
    private synchronized void releaseCpuWakeLock(){
        if(cpuWakeLock!=null){if(cpuWakeLock.isHeld())cpuWakeLock.release();cpuWakeLock=null;}
    }
    private void registerScreenReceiver(){
        if(!options.batterySaver||screenReceiverRegistered)return;
        IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver,filter);screenReceiverRegistered=true;
    }
    private void unregisterScreenReceiver(){
        if(screenReceiverRegistered){try{unregisterReceiver(screenReceiver);}catch(Exception ignored){}screenReceiverRegistered=false;}
    }
    private void update(String value){status=value;Events.add(value);}
    private void foreground(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("vpn","VPN connection",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,TunnelService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        String text=status;
        if(settings!=null&&settings.speedNotification()&&active)
            text=status+"\n↓ "+formatRate(downloadRate)+"  ↑ "+formatRate(uploadRate);
        if(active&&text.equals(lastNotificationText))return;
        lastNotificationText=text;
        Notification notification=new Notification.Builder(this,"vpn").setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(R.string.app_name)).setContentText(text).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"Disconnect",stop).build()).setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=34)startForeground(1,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1,notification);
    }
    private static String formatRate(long bytes){
        return bytes<1024?bytes+" B/s":bytes<1048576?String.format(java.util.Locale.US,"%.1f KB/s",bytes/1024.0):String.format(java.util.Locale.US,"%.1f MB/s",bytes/1048576.0);
    }

    private void connect(){
        try{
            profile=settings.apply(new ProfileStore(this).current());serverName=profile.name();
            try(ServerSocket reserve=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=reserve.getLocalPort();}
            localPort=port;
            update("Verifying server forwarding before enabling VPN…");foreground();
            startCoreWithRepair();
            if(stopping){finish("Disconnected");return;}
            if(!options.isProxyOnly()){
                Builder builder=new Builder().setSession("SNI Tunnel").setMtu(options.gaming?1280:1500)
                    .addAddress("198.18.0.1",30);
                // Always capture IPv6. With the IPv6 option off, Xray blocks it
                // (blackhole ::/0) instead of letting Android send it outside
                // the VPN, which would leak traffic around the tunnel.
                builder.addAddress("fd00:198:18::1",126).addRoute("::",0);
                if(options.bypassPrivate){
                    String[] routes=TunnelOptions.publicRoutes();
                    for(int n=0;n<routes.length;n+=2)builder.addRoute(routes[n],Integer.parseInt(routes[n+1]));
                }else builder.addRoute("0.0.0.0",0);
                if(!options.allowUpstream)builder.addDnsServer(options.dnsBootstrap);
                if(AppSettings.ROUTING_ALLOWED.equals(options.perAppMode)){
                    for(String app:options.allowedApps){
                        try{builder.addAllowedApplication(app);}
                        catch(Exception e){Events.add("Skipping unavailable app: "+app);}
                    }
                }
                if(AppSettings.ROUTING_DISALLOWED.equals(options.perAppMode)){
                    for(String app:options.disallowedApps){
                        try{builder.addDisallowedApplication(app);}
                        catch(Exception e){Events.add("Skipping unavailable app: "+app);}
                    }
                }
                builder.addDisallowedApplication(getPackageName());builder.setMetered(false);
                tun=builder.establish();if(tun==null)throw new Exception("VPN permission was revoked");
                startForwarder();
            }
            if(stopping){finish("Disconnected");return;}
            trafficMeter.reset(android.os.SystemClock.elapsedRealtime());verified=true;connectedAt=System.currentTimeMillis();
            lastCheck=connectedAt;failures=0;retries=0;lastUploaded=lastDownloaded=0;
            lastUsageFlush=connectedAt;pendingUp=pendingDown=0;
            int uid=getApplicationInfo().uid;
            proxyBaseRx=Math.max(0,TrafficStats.getUidRxBytes(uid));proxyBaseTx=Math.max(0,TrafficStats.getUidTxBytes(uid));
            proxyLastRx=proxyBaseRx;proxyLastTx=proxyBaseTx;proxyLastAt=SystemClock.elapsedRealtime();
            update(options.isProxyOnly()?"Proxy active · HTTP + SOCKS5":"VPN active · proxy + DNS verified");foreground();
            monitor=worker.scheduleWithFixedDelay(this::tick,1,1,TimeUnit.SECONDS);
        }catch(Exception|LinkageError error){
            Events.add("Startup: "+error.getClass().getSimpleName()+": "+error.getMessage());
            finish("Connection failed · "+Events.hint());
        }
    }
    /** Starts the core and verifies transport. A TLS failure is retried with the
     * certificate name, then ClientHello fragmentation, then TLS 1.2. A selected
     * DoT/DoQ/UDP transport that the tunnel cannot carry falls back to DoH and
     * saves that choice, so recovery and the next connect use it. */
    private void startCoreWithRepair()throws Exception{
        startCore();
        Exception failure=null;
        boolean verifyDone=false,fragmentDone=options.tlsFragment,tls12Done=profile.value.optBoolean("_sessionTls12",false);
        for(int attempt=0;attempt<4;attempt++){
            int result=verifyTransport();
            if(result==VERIFY_OK)return;
            failure=verifyError;
            if(result==VERIFY_DNS_FAILED){
                if(AppSettings.DNS_DOH.equals(options.dnsType))break;
                String failed=options.dnsType;
                options.useDns(AppSettings.DNS_DOH);
                settings.dnsType(AppSettings.DNS_DOH);
                Events.add("DNS verification failed with "+failed+"; switched to DoH");
                update("Switching DNS to DoH…");foreground();
                stopDatapath();
                startCore();
                continue;
            }
            if(stopping||!profile.value.optString("tls").equals("tls"))break;
            TlsRepair.Step step=TlsRepair.next(failure,verifyDone,fragmentDone,tls12Done);
            if(step==null)break;
            String change;
            switch(step){
                case VERIFY_NAME:
                    profile.value.put("verifyPeerCertByName",profile.value.optString("add"));
                    verifyDone=true;change="certificate name "+profile.value.optString("add");break;
                case FRAGMENT:
                    options.tlsFragment=true;fragmentDone=true;change="TLS fragmentation";break;
                default:
                    profile.value.put("_sessionTls12",true);tls12Done=true;change="TLS 1.2";break;
            }
            Events.add("Automatic repair: the TLS probe failed, retrying with "+change);
            update("Retrying with "+change+"…");foreground();
            stopDatapath();
            startCore();
        }
        if(failure!=null)throw failure;
    }

    private static final int VERIFY_OK=0,VERIFY_TCP_FAILED=1,VERIFY_DNS_FAILED=2;
    private Exception verifyError;

    /** One TCP+DNS probe, keeping the two failure kinds separate so the caller
     * can apply TLS repairs for TCP failures and fall back to DoH for DNS ones. */
    private int verifyTransport(){
        try{
            latency=Probe.verify(port,settings.timeout());
        }catch(Exception e){
            verifyError=e;
            return VERIFY_TCP_FAILED;
        }
        try{
            Probe.verifyDns(port,settings.timeout());
        }catch(Exception e){
            verifyError=e;
            return VERIFY_DNS_FAILED;
        }
        return VERIFY_OK;
    }

    /** Verify after a core restart, falling back from a non-DoH DNS transport to
     * DoH when the tunnel cannot carry it. The working choice is saved. */
    private boolean verifyWithDnsFallback()throws Exception{
        for(int attempt=0;attempt<2;attempt++){
            int result=verifyTransport();
            if(result==VERIFY_OK)return true;
            if(result==VERIFY_DNS_FAILED&&!AppSettings.DNS_DOH.equals(options.dnsType)){
                String failed=options.dnsType;
                options.useDns(AppSettings.DNS_DOH);
                settings.dnsType(AppSettings.DNS_DOH);
                Events.add("DNS verification failed with "+failed+"; switched to DoH");
                update("Switching DNS to DoH…");foreground();
                stopDatapath();
                startCore();
                continue;
            }
            throw verifyError;
        }
        throw verifyError;
    }
    private void startCore()throws Exception{
        config=new File(getFilesDir(),"active-xray.json");
        if(profile.value.optString("tls").equals("tls")&&profile.value.optBoolean("allowInsecure",false)&&profile.value.optString("pinnedPeerCertSha256").trim().isEmpty()){
            update("Discovering server TLS certificate…");foreground();
        }
        Profile runtime=CertificatePin.prepare(profile,settings.timeout());
        if(profile.value.optBoolean("allowInsecure",false))Events.add("Allow insecure enabled: server identity is not authenticated.");
        write(config,runtime.config(port,options).toString());
        Events.beginAttempt();
        if(runtime.value.optBoolean("_sessionTls12",false))Events.add("TLS 1.2 compatibility: core uses native TLS with the discovered session pin.");
        File executable=new File(getApplicationInfo().nativeLibraryDir,"libxray.so");
        if(!executable.canExecute())throw new Exception("Bundled core is not executable on this device");
        core=new ProcessBuilder(executable.getAbsolutePath(),"run","-config",config.getAbsolutePath()).redirectErrorStream(true).start();
        final Process launched=core;
        Thread logs=new Thread(()->{try(BufferedReader reader=new BufferedReader(new InputStreamReader(launched.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)Events.add("Core: "+line);}catch(IOException ignored){}},"core-log");logs.setDaemon(true);logs.start();
        boolean ready=false;
        for(int n=0;n<100&&!stopping;n++){
            if(!core.isAlive())throw new Exception("Core exited before startup");
            try(Socket s=new Socket()){s.connect(new InetSocketAddress("127.0.0.1",port),100);ready=true;break;}catch(IOException e){Thread.sleep(100);}
        }
        if(stopping)throw new InterruptedException("Connection cancelled");
        if(!ready)throw new Exception("Core startup timed out");
    }
    private void startForwarder()throws Exception{
        String yaml="tunnel:\n  mtu: "+(options.gaming?1280:1500)+"\n  ipv4: 198.18.0.1\n  ipv6: 'fd00:198:18::1'\nsocks5:\n  address: 127.0.0.1\n  port: "+port+"\n  udp: 'udp'\nmisc:\n  log-level: error\n  connect-timeout: 10000\n  tcp-read-write-timeout: 300000\n  udp-read-write-timeout: 60000\n";
        File hev=new File(getFilesDir(),"active-tunnel.yml");write(hev,yaml);
        if(!TProxyService.TProxyStartService(hev.getAbsolutePath(),tun.getFd()))throw new Exception("Packet forwarder could not start");
    }
    private void tick(){
        if(stopping||recoveryExhausted)return;
        try{
            if(core==null||!core.isAlive()||(!options.isProxyOnly()&&!TProxyService.TProxyIsRunning())){verified=false;recover(false);return;}
            if(options.isProxyOnly()){
                // No TUN forwarder in proxy mode: measure this app+core UID instead.
                long now=SystemClock.elapsedRealtime();
                long rx=TrafficStats.getUidRxBytes(getApplicationInfo().uid),tx=TrafficStats.getUidTxBytes(getApplicationInfo().uid);
                if(rx!=TrafficStats.UNSUPPORTED&&tx!=TrafficStats.UNSUPPORTED){
                    long elapsed=Math.max(1,now-proxyLastAt);
                    downloaded=Math.max(0,rx-proxyBaseRx);uploaded=Math.max(0,tx-proxyBaseTx);
                    downloadRate=Math.max(0,(rx-proxyLastRx)*1000/elapsed);uploadRate=Math.max(0,(tx-proxyLastTx)*1000/elapsed);
                    proxyLastRx=rx;proxyLastTx=tx;proxyLastAt=now;recordUsage();
                }
            }else{
                long[] stats=TProxyService.TProxyGetStats();
                if(stats!=null&&stats.length>=4){
                    long[] values=trafficMeter.update(stats[1],stats[3],android.os.SystemClock.elapsedRealtime());
                    uploaded=values[0];downloaded=values[1];uploadRate=values[2];downloadRate=values[3];
                    recordUsage();
                }
            }
            if(!verifyRequested&&(!settings.health()||System.currentTimeMillis()-lastCheck<settings.interval()*1000L)){
                if(++foregroundTicks%3==0&&settings.speedNotification())foreground();
                return;
            }
            verifyRequested=false;lastCheck=System.currentTimeMillis();
            latency=Probe.verify(port,settings.timeout());Probe.verifyDns(port,settings.timeout());if(stopping)return;
            verified=true;failures=0;firstFailure=0;
            if(!status.equals("VPN active · proxy + DNS verified")&&!options.isProxyOnly())update("VPN active · proxy + DNS verified");
        }catch(Exception|LinkageError e){
            verified=false;latency=-1;failures++;if(firstFailure==0)firstFailure=System.currentTimeMillis();
            Events.add("Health: "+e.getClass().getSimpleName()+": "+e.getMessage());
            update("Degraded · VPN retained · "+Events.hint());
            if(failures>=3&&System.currentTimeMillis()-firstFailure>=60000)recover(false);
        }
        if(!stopping)foreground();
    }
    private void recordUsage(){
        long up=uploaded-lastUploaded,down=downloaded-lastDownloaded;
        if(up<=0&&down<=0)return;
        pendingUp+=Math.max(0,up);pendingDown+=Math.max(0,down);
        lastUploaded=uploaded;lastDownloaded=downloaded;
        // Batched writes: SharedPreferences is flushed every 30 s and on disconnect.
        if(System.currentTimeMillis()-lastUsageFlush>=30000)flushUsage();
    }
    private void flushUsage(){
        if(usage!=null&&(pendingUp>0||pendingDown>0))usage.add(pendingUp,pendingDown);
        pendingUp=pendingDown=0;lastUsageFlush=System.currentTimeMillis();
    }
    private void recover(boolean manual){
        if(stopping)return;
        if(manual)recoveryExhausted=false;
        if(!manual&&!settings.reconnect()){recoveryExhausted=true;verified=false;update("Degraded · recovery disabled; reconnect manually");foreground();return;}
        if(tun==null&&!options.isProxyOnly()){finish("Disconnected; press Connect to retry");return;}
        verified=false;
        for(int attempt=1;attempt<=3&&!stopping;attempt++){
            Events.beginAttempt();retries=attempt;update("Reconnecting · attempt "+attempt+"/3; tunnel retained");foreground();
            try{
                stopDatapath();trafficMeter.newEpoch(android.os.SystemClock.elapsedRealtime());uploadRate=downloadRate=0;
                if(manual){profile=settings.apply(new ProfileStore(this).current());loadOptions();}
                for(int n=0;n<(1<<(attempt-1))*10&&!stopping;n++)Thread.sleep(100);
                if(stopping)return;
                startCore();verifyWithDnsFallback();
                if(!options.isProxyOnly())startForwarder();
                serverName=profile.name();verified=true;failures=0;firstFailure=0;lastCheck=System.currentTimeMillis();
                update(options.isProxyOnly()?"Proxy active · HTTP + SOCKS5":"VPN active · proxy + DNS verified");foreground();return;
            }catch(Exception|LinkageError e){Events.add("Recovery: "+e.getClass().getSimpleName()+": "+e.getMessage());}
        }
        if(!stopping){recoveryExhausted=true;update("Recovery failed · tunnel retained; reconnect or disconnect");foreground();}
    }
    private void stopDatapath(){
        try{TProxyService.TProxyStopService();}catch(LinkageError ignored){}
        if(core!=null){core.destroy();try{if(!core.waitFor(2,TimeUnit.SECONDS))core.destroyForcibly();}catch(InterruptedException e){Thread.currentThread().interrupt();}core=null;}
    }
    private void write(File file,String value)throws Exception{try(FileOutputStream out=new FileOutputStream(file)){out.write(value.getBytes(StandardCharsets.UTF_8));}}
    private synchronized void finish(String message){
        try{
            stopping=true;verified=false;recordUsage();flushUsage();lastNotificationText="";
            if(monitor!=null){monitor.cancel(false);monitor=null;}
            stopDatapath();
            if(tun!=null){try{tun.close();}catch(IOException ignored){}tun=null;}
            if(config!=null)config.delete();new File(getFilesDir(),"active-tunnel.yml").delete();
            active=false;latency=-1;connectedAt=0;uploaded=0;downloaded=0;uploadRate=downloadRate=0;verifyRequested=false;localPort=0;
            trafficMeter.reset(android.os.SystemClock.elapsedRealtime());
            unregisterScreenReceiver();
            if(!status.equals(message))update(message);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        }finally{releaseCpuWakeLock();}
    }
    @Override public void onRevoke(){stopping=true;worker.execute(()->finish("VPN permission revoked"));}
    @Override public void onDestroy(){try{stopping=true;worker.shutdownNow();finish(status);}finally{releaseCpuWakeLock();super.onDestroy();}}
}
