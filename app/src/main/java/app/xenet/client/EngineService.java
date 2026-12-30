package app.xenet.client;
import android.app.*;import android.content.*;import android.net.*;import android.os.*;import android.content.pm.ServiceInfo;
import go.Seq;import libv2ray.*;import org.json.*;import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.*;
/** All native/network work lives in :engine; UI never waits on a Future or native stop. */
public final class EngineService extends VpnService {
 public static final String CONTROL="app.xenet.client.CONTROL",VPN="vpn",REAL="real",PING="ping",SMART="smart",DIAG="diag",STOP="stop",RECONNECT="reconnect";public static final int REGISTER=1,STATE=2,UNREGISTER=3;
 private static final int PING_WORKERS=5;
 private final Handler main=new Handler(Looper.getMainLooper());private final ExecutorService io=Executors.newSingleThreadExecutor(),closer=Executors.newCachedThreadPool();private final ScheduledExecutorService timer=Executors.newScheduledThreadPool(1);
 private final ReconnectGate reconnectGate=new ReconnectGate();
 private final Tasks tasks=new Tasks(closer);private final List<Messenger> clients=new ArrayList<>();private final Map<String,Net.Result> results=new LinkedHashMap<>();
 private final Set<CoreController> probeCores=Collections.synchronizedSet(new HashSet<>());
 private final Set<SshTunnel> probeSsh=Collections.synchronizedSet(new HashSet<>());
 private final ConcurrentHashMap<String,CertPinEntry> certPins=new ConcurrentHashMap<>();
 private static final class CertPinEntry {
  final String sha256;final long expiresAt;
  CertPinEntry(String s,long exp){sha256=s;expiresAt=exp;}
 }
 private final Messenger binder=new Messenger(new Handler(Looper.getMainLooper(),msg->{if(msg.what==REGISTER&&msg.replyTo!=null){if(!clients.contains(msg.replyTo))clients.add(msg.replyTo);send(msg.replyTo);}else if(msg.what==UNREGISTER)clients.remove(msg.replyTo);return true;}));
 private volatile String activeProfileId="",activeProfileName="",diagJson="";private ConnectionOptions options;private int vpnHttp,vpnSocks;private ConnectivityManager.NetworkCallback watcher;private volatile long networkVersion,lastNetworkChange;private boolean engineReady;private volatile int subscriptionProxyPort;private volatile String state="idle",kind="",error="";private volatile int done=0,total=0;private volatile ParcelFileDescriptor tun;private volatile java.lang.Process tunnelProcess;private volatile CoreController core;private volatile SshTunnel sshTunnel;
 @Override public IBinder onBind(Intent i){return CONTROL.equals(i.getAction())?binder.getBinder():super.onBind(i);}
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent==null)return START_NOT_STICKY;String action=intent.getAction();if(STOP.equals(action)){cancel();return START_NOT_STICKY;}if(RECONNECT.equals(action)){if(reconnectGate.request(kind,state)){state="reconnecting";publish();}else if(tasks.current()==null)stopSelf();return START_NOT_STICKY;}
  if(!Arrays.asList(VPN,REAL,PING,SMART,DIAG).contains(action))return START_NOT_STICKY;
  if(SMART.equals(action)&&tasks.current()!=null&&"connected".equals(state)){
   pendingComparison.set(new Intent(intent));
   return START_NOT_STICKY;
  }
  Tasks.Job job=tasks.begin(action);if(job==null){error="BUSY";publish();return START_NOT_STICKY;}
  reconnectGate.clear();kind=action;state="starting";error="";done=0;diagJson="";results.clear();foreground();publish();String profile=intent.getStringExtra("profile"),scope=intent.getStringExtra("scope");
  io.execute(()->run(job,profile,scope==null?"":scope));return START_NOT_STICKY;
 }
 private volatile String sourceCountry="",exitCountry="";
 private volatile okhttp3.Call sourceCall,exitCall;

 private void locate(int port){
  boolean source=port==0;
  okhttp3.Call previous=source?sourceCall:exitCall;
  if(previous!=null)previous.cancel();
  if(source)sourceCountry="";else exitCountry="";
  try{
   okhttp3.Call call=NetDiagnostics.countryCall(this,port);
   if(source)sourceCall=call;else exitCall=call;
   if(call==null)return;
   call.enqueue(new okhttp3.Callback(){
    public void onFailure(okhttp3.Call request,IOException e){}
    public void onResponse(okhttp3.Call request,okhttp3.Response response){
     try(okhttp3.Response r=response){
      if(!r.isSuccessful()||r.body()==null)return;
      String code=new JSONObject(r.peekBody(16384).string()).optString("country","");
      if(!code.matches("[A-Z]{2}"))return;
      main.post(()->{
       if(request.isCanceled()||request!=(source?sourceCall:exitCall))return;
       if(source)sourceCountry=code;else exitCountry=code;
       publish();
      });
     }catch(Exception ignored){}
    }
   });
  }catch(RuntimeException ignored){}
 }

 private void run(Tasks.Job job,String selected,String scope){
  Store store=new Store(this);
  try {
   JSONObject data=store.transaction(null);options=new ConnectionOptions(data.optJSONObject("options"));List<Profile> all=Store.profiles(data);List<Profile> target=new ArrayList<>();for(Profile p:all)if(scope.isEmpty()||p.group.equals(scope)||(scope.equals("manual")&&p.group.isEmpty()))target.add(p);
   total=target.size();job.check();
   if(VPN.equals(job.kind)){
    Profile p=null;for(Profile row:all)if(row.id.equals(selected))p=row;if(p==null)throw new IOException("NO_PROFILE");
    if(!hasVpn())locate(0);
    runVpnLoop(job,p,false);
   } else if(SMART.equals(job.kind)){
    if(hasVpn())throw new IOException("OTHER_VPN");if(target.isEmpty())throw new IOException("NO_PROFILE");
    locate(0);
    watchNetworks();
    Profile best=chooseTunnel(job,target,store,data,SmartSelector.SPEED.equals(selected),null);
    runVpnLoop(job,best,true);
   } else if(DIAG.equals(job.kind)){
    if(hasVpn())throw new IOException("OTHER_VPN");
    String want=(selected!=null&&!selected.isEmpty())?selected:data.optString("selected");
    Profile p=null;for(Profile row:all)if(row.id.equals(want))p=row;if(p==null)throw new IOException("NO_PROFILE");
    activeProfileId=p.id;activeProfileName=p.name;total=1;done=0;state="testing";publish();
    NetDiagnostics.ProbeResult probe;
    try{
     int http=port(),socks=port();while(socks==http)socks=port();
     startCore(p,http,socks);job.check();
     probe=NetDiagnostics.probeProxy(http,Math.max(options.pingTimeout,5000));
    }catch(InterruptedException e){throw e;}
    catch(Exception e){job.check();probe=new NetDiagnostics.ProbeResult(true,false,-1,"VPN","",Net.error(e),Net.error(e));}
    finally{stopCore();}
    job.check();diagJson=probe.json().toString();done=1;publish();
   } else {
    if(hasVpn())throw new IOException("OTHER_VPN");if(target.isEmpty())throw new IOException("NO_PROFILE");
    runTests(job,target,store);
   }
  } catch(InterruptedException e){error="CANCELLED";}catch(Throwable e){error=e instanceof LinkageError?"CORE_UNAVAILABLE":Net.error(e);}
  finally {state="stopping";publish();cleanup();main.post(()->{tasks.finish(job);kind="";state="idle";publish();stopForeground(true);stopSelf();});}
 }
 private String physicalKey(){
  try{
   ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   Network best=cm.getActiveNetwork();
   NetworkCapabilities caps=cm.getNetworkCapabilities(best);
   if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
    best=null;
    for(Network n:cm.getAllNetworks()){
     NetworkCapabilities c=cm.getNetworkCapabilities(n);
     if(c==null||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
     best=n;
     if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))break;
    }
   }
   if(best!=null)return best+"/"+cm.getLinkProperties(best).getInterfaceName();
  }catch(Exception ignored){}
  return "";
 }
 private static String historyKey(String link,boolean speed,Profile p)throws Exception{
  String key=link+"|"+speed+"|"+p.id+"|"+p.outbounds;
  return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes("UTF-8")),android.util.Base64.NO_WRAP);
 }
 private SmartSelector.Sample checkCandidate(Profile p,boolean full,boolean speed,String current,Tasks.Job job,Set<Tasks> workers,Semaphore transfers)throws Exception{
  Tasks worker=new Tasks(closer);
  workers.add(worker);
  Tasks.Job local=worker.begin(SMART);
  StartedEngine engine=null;
  try{
   job.check();
   int http=vpnHttp;
   if(!p.id.equals(current)){
    http=port();int socks=port();while(socks==http)socks=port();
    engine=createStartedEngine(p,http,socks,full);
    probeCores.add(engine.core);
    if(engine.ssh!=null)probeSsh.add(engine.ssh);
   }
   job.check();
   return Net.smartProbe(p,http,options.pingTimeout,options.pingUrl,worker,local,timer,full,speed,transfers);
  }catch(InterruptedException e){throw e;}
  catch(Exception e){return new SmartSelector.Sample(p,new Net.Result(p.id,-1,0,-1,Net.error(e)));}
  finally{
   worker.finish(local);workers.remove(worker);
   if(engine!=null){
    probeCores.remove(engine.core);
    if(engine.ssh!=null)probeSsh.remove(engine.ssh);
    engine.close();
   }
  }
 }
 private Profile chooseTunnel(Tasks.Job job,List<Profile> target,Store store,JSONObject data,boolean speed,Profile active)throws Exception{
  String current=active==null?"":active.id;
  String link=physicalKey();
  long now=System.currentTimeMillis();
  JSONObject prior=data.optJSONObject("smartHistory");
  Map<String,Double> history=new HashMap<>();
  if(prior!=null&&!link.isEmpty())for(Profile p:target){
   JSONObject entry=prior.optJSONObject(historyKey(link,speed,p));
   if(entry==null)continue;
   long age=now-entry.optLong("at");
   if(age>=0&&age<86400000L)history.put(p.id,entry.optDouble("score",0)/(1+age/14400000.0));
  }
  state="testing";kind=SMART;done=0;total=target.size();publish();
  ensureEngineReady();
  ExecutorService pool=Executors.newFixedThreadPool(4);
  Set<Tasks> workers=Collections.newSetFromMap(new ConcurrentHashMap<Tasks,Boolean>());
  tasks.hook(job,()->{
   pool.shutdownNow();
   for(Tasks worker:workers)worker.stop();
   stopProbeCores();
  });
  Semaphore transfers=new Semaphore(1,true);
  List<SmartSelector.Sample> ranked;
  try{
   SmartSelector selector=new SmartSelector(speed,history,current);
   ranked=selector.rank(target,job,pool,(p,full)->checkCandidate(p,full,speed,current,job,workers,transfers),
    (n,count)->{done=n;total=count;publish();});
  }finally{
   tasks.hook(job,null);
   pool.shutdownNow();
   stopProbeCores();
  }
  job.check();
  if(active==null&&hasVpn())throw new IOException("OTHER_VPN");
  if(!link.isEmpty()&&!link.equals(physicalKey())){
   if(active!=null){error="NETWORK";kind=VPN;return active;}
   throw new IOException("NETWORK");
  }
  synchronized(results){
   for(SmartSelector.Sample sample:ranked)if(REAL.equals(sample.result.kind)){
    sample.result.loaded=Math.max(0,sample.loaded);
    results.put(sample.profile.id,sample.result);
   }
  }
  try{store.transaction(doc->{
   JSONObject saved=doc.optJSONObject("smartHistory");
   if(saved==null)saved=new JSONObject();
   JSONArray keys=saved.names();
   if(keys!=null)for(int i=0;i<keys.length();i++){
    String key=keys.optString(i);
    JSONObject e=saved.optJSONObject(key);
    if(e==null||now-e.optLong("at")>=86400000L)saved.remove(key);
   }
   for(SmartSelector.Sample s:ranked){
    if(!REAL.equals(s.result.kind))continue;
    Store.saveResult(doc,s.result);
    String key=historyKey(link,speed,s.profile);
    if(!link.isEmpty()&&(saved.has(key)||saved.length()<400))
     saved.put(key,new JSONObject().put("score",s.score(speed)).put("at",now));
   }
   doc.put("smartHistory",saved);
  });}catch(Exception ignored){}
  job.check();state="starting";kind=VPN;publish();
  boolean originalRunning=active!=null;
  for(SmartSelector.Sample candidate:ranked){
   job.check();
   Profile p=candidate.profile;
   if(originalRunning&&current.equals(p.id)&&Net.verifyTunnel(p,vpnHttp,options.pingUrl,tasks,job,timer)){
    error="";return active;
   }
   try{
    originalRunning=false;
    activeProfileId=p.id;activeProfileName=p.name;publish();
    if(tun==null)startVpn(job,p);else reconnectNative(job,p);
    job.check();
    if(!Net.verifyTunnel(p,vpnHttp,options.pingUrl,tasks,job,timer))throw new IOException("NETWORK");
    job.check();
    try{store.transaction(doc->doc.put("selected",p.id));}catch(Exception ignored){}
    return p;
   }catch(InterruptedException stop){throw stop;}
   catch(Exception failure){
    stopNativeOnly();
    job.check();
    if("VPN_PERMISSION".equals(failure.getMessage()))throw failure;
   }
  }
  if(originalRunning&&active!=null){error="NO_WORKING_SERVER";return active;}
  throw new IOException("NO_WORKING_SERVER");
 }
 private final java.util.concurrent.atomic.AtomicReference<Intent> pendingComparison=new java.util.concurrent.atomic.AtomicReference<>();
 private void runVpnLoop(Tasks.Job job,Profile p,boolean started)throws Exception {
  conservativeMtu=false;
  activeProfileId=p.id;activeProfileName=p.name;
  if(!started){watchNetworks();startVpn(job,p);}
  job.check();state="connected";locate(vpnHttp);publish();
  long seen=networkVersion,stable=SystemClock.elapsedRealtime();int attempts=0,offlineTicks=0;
  TunnelHealth health=new TunnelHealth();
  health.reset(stable);
  try{
  while(!job.cancelled.get()){
   job.check();
   Intent request=pendingComparison.getAndSet(null);
   if(request!=null){
    Store store=new Store(this);
    JSONObject data=store.transaction(null);
    String scope=request.getStringExtra("scope");
    List<Profile> group=new ArrayList<>();
    for(Profile row:Store.profiles(data)){
     if(scope==null||scope.isEmpty()||row.group.equals(scope)||("manual".equals(scope)&&row.group.isEmpty()))group.add(row);
    }
    boolean speed=SmartSelector.SPEED.equals(request.getStringExtra("profile"));
    p=chooseTunnel(job,group,store,data,speed,p);
    seen=networkVersion;stable=SystemClock.elapsedRealtime();health.reset(stable);
    state="connected";locate(vpnHttp);publish();
    continue;
   }
   boolean manual=reconnectGate.take();
   if(!physicalNetwork())offlineTicks++;else offlineTicks=0;
   boolean offline=offlineTicks>=4;
   boolean failed=!(usingHev?TProxyService.running():tunnelProcess!=null&&alive(tunnelProcess))||core==null||!core.getIsRunning()||(sshTunnel!=null&&!sshTunnel.isConnected());
   long now=SystemClock.elapsedRealtime();
   boolean changed=networkVersion!=seen&&RetryPolicy.settled(now,lastNetworkChange);
   if(manual||offline||changed)conservativeMtu=false;
   if(options.reconnect&&!offline&&!changed&&!failed&&!manual){
    failed=health.check(now,closer,vpnHttp,options.pingUrl);
    if(failed&&options.autoMtu)conservativeMtu=true;
   }
   if(offline&&options.reconnect){
    // Internet genuinely dropped for 2s+ (e.g. phone call or signal loss): cleanly pause until internet returns.
    offlineTicks=0;
    stopNativeOnly();
    state="waiting_network";publish();
    while(!physicalNetwork()){pause(job,800);}
    pause(job,1500);job.check();
    attempts=0;
    state="reconnecting";publish();
    boolean restored=false;
    int maxRetries=Math.max(options.retryCount,5);
    while(!restored){
     job.check();
     if(!physicalNetwork()){state="waiting_network";publish();while(!physicalNetwork()){pause(job,800);}pause(job,1500);state="reconnecting";publish();attempts=0;}
     int delay=RetryPolicy.delayMillis(++attempts,maxRetries,options.retryDelay);
     if(delay<0)throw new IOException("RECONNECT_FAILED");
     if(attempts>1)pause(job,delay);
     job.check();
     try{reconnectNative(job,p);restored=true;}
     catch(InterruptedException stop){throw stop;}
     catch(Exception retry){if(attempts>=maxRetries)throw new IOException("RECONNECT_FAILED");}
    }
    job.check();if(offline||changed||networkVersion!=seen)locate(0);
    seen=networkVersion;stable=SystemClock.elapsedRealtime();health.reset(stable);state="connected";locate(vpnHttp);publish();
    continue;
   }
   if(manual||failed||(options.reconnect&&changed)){
    if(!options.reconnect&&!manual)throw new IOException("TUN_EXIT");
    state="reconnecting";publish();
    if(manual||now-stable>60000)attempts=0;
    boolean restored=false;
    while(!restored){
     job.check();
     if(!physicalNetwork()){stopNativeOnly();state="waiting_network";publish();while(!physicalNetwork()){pause(job,800);}pause(job,1500);state="reconnecting";publish();attempts=0;}
     int delay=RetryPolicy.delayMillis(++attempts,options.retryCount,options.retryDelay);
     if(delay<0)throw new IOException("RECONNECT_FAILED");
     if(!(manual&&attempts==1)&&attempts>1)pause(job,delay);
     job.check();
     try{reconnectNative(job,p);restored=true;}
     catch(InterruptedException stop){throw stop;}
     catch(Exception retry){if(attempts>=options.retryCount)throw new IOException("RECONNECT_FAILED");}
    }
    job.check();if(offline||changed||networkVersion!=seen)locate(0);
    seen=networkVersion;stable=SystemClock.elapsedRealtime();health.reset(stable);state="connected";locate(vpnHttp);publish();
   }
   pause(job,500);
  }
  }finally{health.reset(0);}
 }
 private void reconnectNative(Tasks.Job job,Profile p)throws Exception {
  stopNativeOnly();
  if(options.autoMtu&&desiredMtu(p)!=tunnelMtu){
   startVpn(job,p);
   return;
  }
  vpnHttp=port();vpnSocks=port();while(vpnSocks==vpnHttp)vpnSocks=port();
  startCore(p,vpnHttp,vpnSocks);
  job.check();
  launchTunnel(job,vpnSocks);
 }
 private void runTests(Tasks.Job job,List<Profile> target,Store store)throws Exception {
  state="testing";done=0;total=target.size();publish();
  List<String> targetIds=new ArrayList<>(target.size());for(Profile p:target)targetIds.add(p.id);
  try{store.transaction(d->Store.clearResults(d,targetIds));}catch(Exception ignored){}
  ensureEngineReady();
  boolean real=REAL.equals(job.kind);
  int workers=Math.min(real?1:PING_WORKERS,target.size());
  ExecutorService pool=Executors.newFixedThreadPool(workers);
  ConcurrentLinkedQueue<Profile> queue=new ConcurrentLinkedQueue<>(target);
  List<Net.Result> pendingSave=Collections.synchronizedList(new ArrayList<>());
  CountDownLatch latch=new CountDownLatch(workers);
  List<Tasks> activeTasks=new CopyOnWriteArrayList<>();
  tasks.hook(job,()->{
   pool.shutdownNow();
   for(Tasks worker:activeTasks)worker.stop();
   stopProbeCores();
  });
  try {
   for(int w=0;w<workers;w++){
    pool.execute(()->{
     Tasks localTasks=new Tasks(closer);
     activeTasks.add(localTasks);
     try {
      Profile p;
      while(!job.cancelled.get()&&(p=queue.poll())!=null){
       if(hasVpn())break;
       Net.Result result;
       StartedEngine localEng=null;
       Tasks.Job localJob=localTasks.begin(real?REAL:PING);
       try {
        int http=port(),socks=port();while(socks==http)socks=port();
        localEng=createStartedEngine(p,http,socks,real);
        probeCores.add(localEng.core);
        if(localEng.ssh!=null)probeSsh.add(localEng.ssh);
        if(job.cancelled.get())break;
        result=real
         ?Net.measure(p,http,options.pingTimeout,options.pingUrl,localTasks,localJob,timer)
         :Net.pingThroughProxy(p,http,options.pingTimeout,options.pingUrl,localTasks,localJob);
       } catch(InterruptedException e){break;}
       catch(Exception e){
        if(job.cancelled.get())break;
        result=new Net.Result(p.id,real?REAL:PING,-1,0,-1,Net.error(e),System.currentTimeMillis());
       } finally {
        if(localJob!=null)localTasks.finish(localJob);
        if(localEng!=null){
         probeCores.remove(localEng.core);
         if(localEng.ssh!=null)probeSsh.remove(localEng.ssh);
         localEng.close();
        }
       }
       if(job.cancelled.get())break;
       synchronized(results){results.put(p.id,result);}
       pendingSave.add(result);
       if(pendingSave.size()>=3)flushResults(store,pendingSave);
       synchronized(EngineService.this){done++;}
       publish();
      }
     } finally {latch.countDown();}
    });
   }
   while(!latch.await(150,TimeUnit.MILLISECONDS)){job.check();}
   job.check();
   if(hasVpn())throw new IOException("OTHER_VPN");
  } finally {
   tasks.hook(job,null);
   pool.shutdownNow();
   stopProbeCores();
   flushResults(store,pendingSave);
  }
 }
 private void flushResults(Store store,List<Net.Result> batch){
  List<Net.Result> copy;
  synchronized(batch){if(batch.isEmpty())return;copy=new ArrayList<>(batch);batch.clear();}
  try{store.transaction(d->{for(Net.Result r:copy)Store.saveResult(d,r);});}catch(Exception ignored){}
 }
 private static final class StartedEngine {
  final CoreController core;final SshTunnel ssh;
  StartedEngine(CoreController c,SshTunnel s){core=c;ssh=s;}
  void close(){
   if(core!=null)try{core.stopLoop();}catch(Exception ignored){}
   if(ssh!=null)try{ssh.close();}catch(Exception ignored){}
  }
 }
 private void stopProbeCores(){
  List<CoreController> copy;
  synchronized(probeCores){copy=new ArrayList<>(probeCores);probeCores.clear();}
  for(CoreController c:copy)try{c.stopLoop();}catch(Exception ignored){}
  List<SshTunnel> sshCopy;
  synchronized(probeSsh){sshCopy=new ArrayList<>(probeSsh);probeSsh.clear();}
  for(SshTunnel s:sshCopy)try{s.close();}catch(Exception ignored){}
 }
 private int port()throws Exception {try(ServerSocket s=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){return s.getLocalPort();}}
 private synchronized void ensureEngineReady(){
  if(!engineReady){
   for(String asset:new String[]{"geosite.dat","geoip.dat"}){
    File geo=new File(getFilesDir(),asset);
    if(!geo.isFile()||geo.length()<100000){
     File tmp=new File(getFilesDir(),asset+".tmp");
     try(InputStream in=getAssets().open(asset);FileOutputStream out=new FileOutputStream(tmp)){
      byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
      out.flush();
      tmp.renameTo(geo);
     }catch(Exception ignored){tmp.delete();}
    }
   }
   Seq.setContext(getApplicationContext());Libv2ray.initCoreEnv(getFilesDir().getAbsolutePath(),"");engineReady=true;
  }
 }
 private String resolveCertPin(Profile p){
  if(!CoreConfig.needsCertPin(p))return null;
  String req=CoreConfig.certPinTargetJson(p,Math.max(options.pingTimeout,4000));
  if(req==null)return null;
  long now=SystemClock.elapsedRealtime();
  CertPinEntry cached=certPins.get(req);
  if(cached!=null&&cached.expiresAt>now)return cached.sha256;
  try{
   String resp=Libv2ray.fetchTlsCertSha256(req);
   if(resp!=null&&!resp.isEmpty()){
    JSONObject o=new JSONObject(resp);
    String sha=o.optString("sha256","").trim();
    if(!sha.isEmpty()){
     certPins.put(req,new CertPinEntry(sha,now+15*60_000L));
     return sha;
    }
   }
  }catch(Throwable ignored){}
  return null;
 }
 private StartedEngine createStartedEngine(Profile p,int http,int socks,boolean dualSsh)throws Exception {
  ensureEngineReady();
  boolean hasGeosite=options.bypassIran&&new File(getFilesDir(),"geosite.dat").isFile()&&new File(getFilesDir(),"geoip.dat").isFile();
  SshTunnel ssh=null;
  ConnectionOptions runtimeOptions=options;
  if(tun!=null&&options.autoMtu&&tunnelMtu!=options.mtu)
   runtimeOptions=new ConnectionOptions(options.json().put("mtu",tunnelMtu));
  String configJson;
  try{
  if("ssh".equals(p.protocol)){
   ssh=SshTunnel.start(new File(getFilesDir(),"ssh-hosts"),p,0,Math.max(options.pingTimeout,8000),dualSsh);
   configJson=CoreConfig.buildForLocalSocks(ssh.localPort,http,socks,runtimeOptions,hasGeosite);
  }else{
   String certSha256=resolveCertPin(p);
   configJson=CoreConfig.build(p,http,socks,runtimeOptions,hasGeosite,certSha256);
  }
   CoreController c=Libv2ray.newCoreController(new CoreCallbackHandler(){public long startup(){return 0;}public long shutdown(){return 0;}public long onEmitStatus(long l,String s){return 0;}});
   c.startLoop(configJson,0);
   if(!c.getIsRunning())throw new IOException("CORE_START");
   return new StartedEngine(c,ssh);
  }catch(Exception e){
   if(ssh!=null)try{ssh.close();}catch(Exception ignored){}
   throw e;
  }
 }
 private void startCore(Profile p,int http,int socks)throws Exception {
  StartedEngine eng=createStartedEngine(p,http,socks,true);
  core=eng.core;sshTunnel=eng.ssh;subscriptionProxyPort=http;
 }
 private void stopCore(){
  subscriptionProxyPort=0;
  CoreController c=core;core=null;if(c!=null)try{c.stopLoop();}catch(Exception ignored){}
  SshTunnel s=sshTunnel;sshTunnel=null;if(s!=null)try{s.close();}catch(Exception ignored){}
 }
 private int tunnelMtu;
 private boolean conservativeMtu;
 private int desiredMtu(Profile profile){
  if(!options.autoMtu)return options.mtu;
  if(conservativeMtu)return 1280;
  return AdaptiveMtu.detect((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE),"ssh".equals(profile.protocol));
 }
 private void startVpn(Tasks.Job job,Profile p)throws Exception {
  vpnHttp=port();vpnSocks=port();while(vpnSocks==vpnHttp)vpnSocks=port();
  int newMtu=desiredMtu(p);
  Builder b=new Builder().setSession("Xenet").setMtu(newMtu).addAddress("172.19.0.2",30).addRoute("0.0.0.0",0).addDnsServer(options.dns).addDnsServer("1.1.1.1".equals(options.dns)?"8.8.8.8":"1.1.1.1");
  if(options.ipv6){
   b.addAddress("fdfe:dcba:9876::2",126).addRoute("::",0);
  }
  if(Build.VERSION.SDK_INT>=22)b.setUnderlyingNetworks(null);
  if(Build.VERSION.SDK_INT>=29)b.setMetered(false);
  Set<String> installed=new HashSet<>();installed.add(getPackageName());for(String name:options.packages)try{getPackageManager().getApplicationInfo(name,0);installed.add(name);}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
  AppRoutePolicy route=AppRoutePolicy.resolve(options,getPackageName(),installed);
  for(String name:route.apps){try{if(route.allow)b.addAllowedApplication(name);else b.addDisallowedApplication(name);}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}}
  ParcelFileDescriptor replacement=b.establish();
  if(replacement==null)throw new IOException("VPN_PERMISSION");
  ParcelFileDescriptor previous=tun;
  tun=replacement;tunnelMtu=newMtu;
  if(previous!=null)previous.close();
  job.check();startCore(p,vpnHttp,vpnSocks);job.check();launchTunnel(job,vpnSocks);
 }
 private boolean usingHev;
 private void launchTunnel(Tasks.Job job,int socks)throws Exception {
  job.check();
  try{
   usingHev=TProxyService.start(getFilesDir(),tun.getFd(),socks,tunnelMtu,options.ipv6);
  }catch(LinkageError|IOException unavailable){usingHev=false;}
  if(usingHev){
   pause(job,500);
   if(TProxyService.running())return;
   TProxyService.stop();
   usingHev=false;
  }
  job.check();
  String path=new File(getFilesDir(),"tunnel.sock").getAbsolutePath();new File(path).delete();
  List<String> cmd=TunCommand.build(new File(getApplicationInfo().nativeLibraryDir,"libtun2socks.so").getAbsolutePath(),path,socks,tunnelMtu);
  tunnelProcess=new ProcessBuilder(cmd).directory(getFilesDir()).redirectErrorStream(true).start();final java.lang.Process proc=tunnelProcess;closer.execute(()->{try(InputStream in=proc.getInputStream()){byte[] buf=new byte[512];while(in.read(buf)!=-1){}}catch(Exception ignored){}});
  boolean sent=false;for(int retry=0;retry<30;retry++){job.check();try(LocalSocket socket=new LocalSocket()){socket.connect(new LocalSocketAddress(path,LocalSocketAddress.Namespace.FILESYSTEM));socket.setFileDescriptorsForSend(new java.io.FileDescriptor[]{tun.getFileDescriptor()});socket.getOutputStream().write(42);sent=true;break;}catch(IOException e){Thread.sleep(100);}}
  if(!sent)throw new IOException("TUN_NOT_READY");job.check();
 }
 private static boolean alive(java.lang.Process p){try{p.exitValue();return false;}catch(IllegalThreadStateException e){return true;}}
 private boolean hasVpn(){ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(cm==null)return false;for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;}return false;}
 private void cancel(){Tasks.Job j=tasks.current();if(j==null){state="idle";kind="";activeProfileId="";activeProfileName="";error="CANCELLED";XenetTileService.saveState(this,"idle","");publish();stopForeground(true);stopSelf();return;}tasks.stop();state="stopping";publish();
  // Last resort: kill only :engine if native cleanup remains stuck. UI process survives.
  main.postDelayed(()->{if(tasks.requiresReset(j)){XenetTileService.saveState(this,"idle","");java.lang.Process p=tunnelProcess;if(p!=null)p.destroy();try{if(tun!=null)tun.close();}catch(Exception ignored){}stopForeground(true);android.os.Process.killProcess(android.os.Process.myPid());}},3000);
 }
 private void stopNativeOnly(){
  okhttp3.Call previous=exitCall;exitCall=null;if(previous!=null)previous.cancel();
  exitCountry="";
  if(usingHev){TProxyService.stop();usingHev=false;}
  java.lang.Process p=tunnelProcess;tunnelProcess=null;if(p!=null){p.destroy();try{if(Build.VERSION.SDK_INT>=26)p.waitFor(250,TimeUnit.MILLISECONDS);else Thread.sleep(80);}catch(Exception ignored){}}stopCore();stopProbeCores();}
 private void cleanup(){
  okhttp3.Call previous=sourceCall;sourceCall=null;if(previous!=null)previous.cancel();
  sourceCountry="";
  pendingComparison.set(null);reconnectGate.clear();if(watcher!=null)try{((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(watcher);}catch(Exception ignored){}watcher=null;stopNativeOnly();try{if(tun!=null)tun.close();}catch(Exception ignored){}tun=null;activeProfileId="";activeProfileName="";}
 private void pause(Tasks.Job job,int ms)throws InterruptedException{long end=SystemClock.elapsedRealtime()+ms;while(SystemClock.elapsedRealtime()<end){job.check();Thread.sleep(Math.min(100,Math.max(1,end-SystemClock.elapsedRealtime())));}job.check();}
 private boolean physicalNetwork(){ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(cm==null)return false;for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;}return false;}
 private void watchNetworks(){
  ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
  if(cm==null)return;
  watcher=new ConnectivityManager.NetworkCallback(){
   private String activeNet="";
   private int linkMtu;
   @Override public void onLinkPropertiesChanged(Network n,LinkProperties lp){
    if(Build.VERSION.SDK_INT<29||!activeNet.equals(String.valueOf(n))||lp.getMtu()<=0)return;
    if(options.autoMtu&&linkMtu>0&&linkMtu!=lp.getMtu()){
     lastNetworkChange=SystemClock.elapsedRealtime();networkVersion++;
    }
    linkMtu=lp.getMtu();
   }
   public void onAvailable(Network n){
    String id=String.valueOf(n);
    if(!activeNet.equals(id))linkMtu=0;
    if(activeNet.isEmpty()){activeNet=id;return;}
    if(!activeNet.equals(id)){activeNet=id;lastNetworkChange=SystemClock.elapsedRealtime();networkVersion++;}
   }
   public void onLost(Network n){
    String id=String.valueOf(n);
    if(activeNet.equals(id)){activeNet="";lastNetworkChange=SystemClock.elapsedRealtime();networkVersion++;}
   }
  };
  try{cm.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),watcher);}catch(Exception ignored){watcher=null;}
 }
 private void foreground(){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel("xenet_engine","Xenet",NotificationManager.IMPORTANCE_LOW);ch.setSound(null,null);nm.createNotificationChannel(ch);}Intent open=new Intent(this,MainActivity.class);int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
  PendingIntent content=PendingIntent.getActivity(this,1,open,flags),stop=PendingIntent.getService(this,2,new Intent(this,EngineService.class).setAction(STOP),flags),reconnect=PendingIntent.getService(this,3,new Intent(this,EngineService.class).setAction(RECONNECT),flags);
  boolean connected=state.equals("connected")&&VPN.equals(kind);String label=state.equals("stopping")?"Stopping…":state.equals("waiting_network")?"Paused (No internet)":state.equals("reconnecting")?"Reconnecting…":state.equals("starting")?"Connecting…":connected?"Connected":DIAG.equals(kind)?"Checking VPN…":SMART.equals(kind)?"Testing every server ("+done+"/"+total+")":"Testing "+done+" / "+total;
  String description=state.equals("waiting_network")?"Waiting for internet to reconnect…":VPN.equals(kind)&&!activeProfileName.isEmpty()?activeProfileName:label;
  Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"xenet_engine"):new Notification.Builder(this);
  builder.setSmallIcon(R.drawable.notice).setContentTitle("Xenet · "+label).setContentText(description).setContentIntent(content).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setUsesChronometer(false).addAction(R.drawable.ic_power,"Stop",stop).setVisibility(Notification.VISIBILITY_PRIVATE);
  if(connected){builder.setStyle(new Notification.BigTextStyle().bigText("Connected to: "+activeProfileName));builder.addAction(R.drawable.ic_refresh,"Reconnect",reconnect);}
  Notification.Builder publicBuilder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"xenet_engine"):new Notification.Builder(this);builder.setPublicVersion(publicBuilder.setShowWhen(false).setUsesChronometer(false).setSmallIcon(R.drawable.notice).setContentTitle("Xenet").setContentText("VPN or connection test is running").setVisibility(Notification.VISIBILITY_PUBLIC).build());
  Notification n=builder.build();if(Build.VERSION.SDK_INT>=34)startForeground(17,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);else startForeground(17,n);
 }
 private Bundle snapshot(){Bundle b=new Bundle();b.putString("state",state);b.putString("kind",kind);b.putString("error",error);b.putString("activeProfileId",activeProfileId);b.putString("sourceCountry",sourceCountry);b.putString("exitCountry",exitCountry);b.putString("activeProfileName",activeProfileName);b.putInt("done",done);b.putInt("total",total);b.putInt("subscriptionProxyPort",subscriptionProxyPort);b.putString("diagResult",diagJson);JSONArray a=new JSONArray();synchronized(results){for(Net.Result r:results.values())try{a.put(r.json());}catch(Exception ignored){}}b.putString("results",a.toString());return b;}
 private void send(Messenger m){try{Message msg=Message.obtain(null,STATE);msg.setData(snapshot());m.send(msg);}catch(RemoteException e){clients.remove(m);}}
 private void publish(){XenetTileService.saveState(this,state,activeProfileName);main.post(()->{if(!state.equals("idle"))foreground();for(Messenger m:new ArrayList<>(clients))send(m);});}
 @Override public void onRevoke(){cancel();}
 @Override public void onTrimMemory(int level){
  super.onTrimMemory(level);
  SshTunnel tunnel=sshTunnel;
  if(tunnel!=null)tunnel.trimBuffers();
 }
 @Override public void onDestroy(){XenetTileService.saveState(this,"idle","");tasks.stop();io.shutdown();timer.shutdown();if(watcher!=null)try{((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(watcher);}catch(Exception ignored){}super.onDestroy();}
}
