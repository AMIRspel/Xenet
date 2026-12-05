package app.xenet.client;
import android.content.Context;import android.net.*;import android.os.Build;
import okhttp3.*;import org.json.*;import java.io.*;import java.net.*;import java.text.SimpleDateFormat;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** High-accuracy VPN & direct internet speed test (median ping, jitter, multi-stream download/upload, ISP/IP, and copyable report). */
public final class NetDiagnostics {
 public static final String DIRECT_PRIMARY="https://cp.cloudflare.com/generate_204";
 public static final String DIRECT_FALLBACK="https://www.gstatic.com/generate_204";
 public static final String DIRECT_HTTP_FALLBACK="http://captive.apple.com/hotspot-detect.html";
 public static final String UPLOAD_URL="https://speed.cloudflare.com/__up";
 public static final String META_URL="https://speed.cloudflare.com/meta";
 private static final int STREAM_DOWN_BYTES=25*1024*1024;
 private static final long DOWN_WARMUP_MS=1000;
 private static final long DOWN_MEASURE_MS=5000;
 private static final long UP_MEASURE_MS=5000;

 public static final class ProbeResult {
  public final boolean ok,tested;
  public final long latencyMs,jitterMs;
  public final double downloadMbps,uploadMbps;
  public final String networkType,endpoint,error,detail,ip,isp;
  public ProbeResult(boolean tested,boolean ok,long latencyMs,String networkType,String endpoint,String error,String detail){
   this(tested,ok,latencyMs,-1,-1,-1,networkType,endpoint,error,detail,"","");
  }
  public ProbeResult(boolean tested,boolean ok,long latencyMs,double downloadMbps,double uploadMbps,String networkType,String endpoint,String error,String detail){
   this(tested,ok,latencyMs,-1,downloadMbps,uploadMbps,networkType,endpoint,error,detail,"","");
  }
  public ProbeResult(boolean tested,boolean ok,long latencyMs,long jitterMs,double downloadMbps,double uploadMbps,String networkType,String endpoint,String error,String detail,String ip,String isp){
   this.tested=tested;this.ok=ok;this.latencyMs=latencyMs;this.jitterMs=jitterMs;
   this.downloadMbps=downloadMbps;this.uploadMbps=uploadMbps;
   this.networkType=networkType==null?"":networkType;
   this.endpoint=endpoint==null?"":endpoint;
   this.error=error==null?"":error;
   this.detail=detail==null?"":detail;
   this.ip=ip==null?"":ip;
   this.isp=isp==null?"":isp;
  }
  public JSONObject json()throws Exception {
   return Parser.obj("tested",tested,"ok",ok,"latencyMs",latencyMs,"jitterMs",jitterMs,"downloadMbps",downloadMbps,"uploadMbps",uploadMbps,"networkType",networkType,"endpoint",endpoint,"error",error,"detail",detail,"ip",ip,"isp",isp);
  }
  public static ProbeResult from(JSONObject o){
   if(o==null)return new ProbeResult(false,false,-1,"","","","");
   return new ProbeResult(o.optBoolean("tested",false),o.optBoolean("ok",false),o.optLong("latencyMs",-1),o.optLong("jitterMs",-1),o.optDouble("downloadMbps",-1),o.optDouble("uploadMbps",-1),o.optString("networkType"),o.optString("endpoint"),o.optString("error"),o.optString("detail"),o.optString("ip"),o.optString("isp"));
  }
 }

 public static final class Verdict {
  public final String title,summary;
  public Verdict(String title,String summary){this.title=title;this.summary=summary;}
 }

 public static boolean hasOtherVpn(Context context,boolean xenetConnected){
  if(xenetConnected)return false;
  ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
  if(cm==null)return false;
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities c=cm.getNetworkCapabilities(n);
   if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;
  }
  return false;
 }

 private static final class PhysicalNet {
  final Network network;final String type;
  PhysicalNet(Network n,String t){network=n;type=t;}
 }

 private static PhysicalNet findPhysicalNetwork(Context context){
  ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
  if(cm==null)return new PhysicalNet(null,"Offline");
  Network physical=null,fallback=null;
  String netType="Offline",fallbackType="Network";
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities c=cm.getNetworkCapabilities(n);
   if(c==null||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
   String type=c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile data":c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"Network";
   boolean validated=Build.VERSION.SDK_INT>=23&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
   if(validated){physical=n;netType=type;break;}
   if(fallback==null){fallback=n;fallbackType=type;}
  }
  if(physical==null&&fallback!=null){physical=fallback;netType=fallbackType;}
  return new PhysicalNet(physical,netType);
 }

 private static OkHttpClient directClient(Network targetNet,int timeoutMs){
  int ioTimeout=Math.max(timeoutMs,6000);
  return Net.CLIENT.newBuilder()
   .proxy(java.net.Proxy.NO_PROXY)
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+8000,TimeUnit.MILLISECONDS)
   .socketFactory(targetNet.getSocketFactory())
   .dns(hostname->{
    InetAddress[] addrs=targetNet.getAllByName(hostname);
    if(addrs==null||addrs.length==0)throw new UnknownHostException(hostname);
    return Arrays.asList(addrs);
   })
   .build();
 }

 private static OkHttpClient proxyClient(int httpPort,int timeoutMs){
  int ioTimeout=Math.max(timeoutMs,6000);
  return Net.CLIENT.newBuilder()
   .proxy(new java.net.Proxy(java.net.Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort)))
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+8000,TimeUnit.MILLISECONDS)
   .build();
 }

 public static ProbeResult probeDirect(Context context,int timeoutMs){return probeDirectInternal(context,timeoutMs,false);}
 public static ProbeResult probeDirectFull(Context context,int timeoutMs){return probeDirectInternal(context,timeoutMs,true);}

 private static ProbeResult probeDirectInternal(Context context,int timeoutMs,boolean withSpeed){
  PhysicalNet phys=findPhysicalNetwork(context);
  if(phys.network==null){
   return new ProbeResult(true,false,-1,-1,-1,-1,"Offline","","OFFLINE","No active Wi-Fi or mobile network detected.","","");
  }
  OkHttpClient client=directClient(phys.network,timeoutMs);
  try {
   ProbeResult ping=runDirectPing(client,phys.type);
   if(!ping.ok||!withSpeed)return ping;
   String[] meta=fetchMeta(client);
   double down=measureDownloadAccurate(client);
   double up=measureUploadAccurate(client);
   return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 private static ProbeResult runDirectPing(OkHttpClient client,String netType){
  ProbeResult primary=runMedianPing(client,DIRECT_PRIMARY,netType);
  if(primary.ok)return primary;
  ProbeResult second=runMedianPing(client,DIRECT_FALLBACK,netType);
  if(second.ok)return second;
  ProbeResult plain=runSingle(client,DIRECT_HTTP_FALLBACK,netType,false);
  if(plain.ok){
   return new ProbeResult(true,true,plain.latencyMs,-1,-1,-1,netType,plain.endpoint,"","HTTP reachable (HTTPS direct probes failed: "+primary.error+")","","");
  }
  return primary;
 }

 public static ProbeResult probeProxy(int httpPort,int timeoutMs){return probeProxyInternal(httpPort,timeoutMs,false);}
 public static ProbeResult probeProxyFull(int httpPort,int timeoutMs){return probeProxyInternal(httpPort,timeoutMs,true);}

 private static ProbeResult probeProxyInternal(int httpPort,int timeoutMs,boolean withSpeed){
  OkHttpClient client=proxyClient(httpPort,timeoutMs);
  try {
   ProbeResult ping=runMedianPing(client,Net.PING_URL_PRIMARY,"VPN");
   if(!ping.ok){
    ProbeResult second=runMedianPing(client,Net.PING_URL_FALLBACK,"VPN");
    if(second.ok)ping=second;
   }
   if(!ping.ok||!withSpeed)return ping;
   String[] meta=fetchMeta(client);
   double down=measureDownloadAccurate(client);
   double up=measureUploadAccurate(client);
   return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 /** Fetches client IP and ISP/country from Cloudflare meta endpoint to verify routing. */
 private static String[] fetchMeta(OkHttpClient client){
  Request req=new Request.Builder().url(META_URL).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  try(Response r=client.newCall(req).execute()){
   if(!r.isSuccessful()||r.body()==null)return new String[]{"",""};
   JSONObject o=new JSONObject(r.body().string());
   String ip=o.optString("clientIp","");
   String country=o.optString("country","");
   String org=o.optString("asOrganization","");
   String isp=country.isEmpty()?org:(org.isEmpty()?country:(country+" · "+org));
   return new String[]{ip,isp};
  }catch(Exception ignored){return new String[]{"",""};}
 }

 /** 1 warmup + 3 measured samples on keep-alive connection -> median ping + jitter. */
 static ProbeResult runMedianPing(OkHttpClient client,String url,String netType){
  Request req=new Request.Builder().url(url).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  long warmMs;
  long t0=System.nanoTime();
  try(Response r=client.newCall(req).execute()){
   warmMs=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-t0));
   if(r.code()!=204&&r.code()!=200)return new ProbeResult(true,false,-1,netType,url,"HTTP_"+r.code(),"Server returned HTTP "+r.code());
  }catch(Exception e){
   String err=Net.error(e);
   return new ProbeResult(true,false,-1,netType,url,err,err);
  }
  List<Long> samples=new ArrayList<>(3);
  for(int i=0;i<3;i++){
   long s=System.nanoTime();
   try(Response r=client.newCall(req).execute()){
    if(r.code()==204||r.code()==200)samples.add(Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-s)));
   }catch(Exception ignored){}
  }
  if(samples.isEmpty()){
   return new ProbeResult(true,true,warmMs,0,-1,-1,netType,url,"","Reachable","","");
  }
  long jitter=computeJitter(samples);
  Collections.sort(samples);
  long median=samples.get(samples.size()/2);
  return new ProbeResult(true,true,median,jitter,-1,-1,netType,url,"","Reachable","","");
 }

 static long computeJitter(List<Long> samples){
  if(samples==null||samples.size()<2)return 0;
  long sum=0;
  for(int i=1;i<samples.size();i++)sum+=Math.abs(samples.get(i)-samples.get(i-1));
  return sum/(samples.size()-1);
 }

 /** 3 parallel streams with 1s TCP slow-start warmup excluded + 5s steady-state measurement. */
 static double measureDownloadAccurate(OkHttpClient client){
  double speed=runParallelDownload(client,3,"https://speed.cloudflare.com/__down?bytes="+STREAM_DOWN_BYTES+"&xenet=");
  if(speed>=0)return speed;
  return runParallelDownload(client,2,Net.REAL_FALLBACK_URL+"?xenet=");
 }

 private static double runParallelDownload(OkHttpClient client,int streams,String urlPrefix){
  ExecutorService pool=Executors.newFixedThreadPool(streams);
  AtomicLong steadyBytes=new AtomicLong(),totalBytes=new AtomicLong();
  long startNs=System.nanoTime();
  long warmupEndNs=startNs+TimeUnit.MILLISECONDS.toNanos(DOWN_WARMUP_MS);
  long deadlineNs=warmupEndNs+TimeUnit.MILLISECONDS.toNanos(DOWN_MEASURE_MS);
  CountDownLatch latch=new CountDownLatch(streams);
  List<Call> calls=Collections.synchronizedList(new ArrayList<>());
  for(int i=0;i<streams;i++){
   final int idx=i;
   pool.execute(()->{
    Request req=new Request.Builder().url(urlPrefix+System.nanoTime()+"_"+idx).header("Accept-Encoding","identity").header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
    Call call=client.newCall(req);
    calls.add(call);
    try(Response r=call.execute()){
     if(r.code()!=200||r.body()==null)return;
     try(InputStream in=r.body().byteStream()){
      byte[] buf=new byte[32768];
      while(System.nanoTime()<deadlineNs){
       int n=in.read(buf);
       if(n<0)break;
       long now=System.nanoTime();
       totalBytes.addAndGet(n);
       if(now>=warmupEndNs&&now<=deadlineNs)steadyBytes.addAndGet(n);
      }
     }
    }catch(Exception ignored){}
    finally{call.cancel();latch.countDown();}
   });
  }
  try{
   latch.await(DOWN_WARMUP_MS+DOWN_MEASURE_MS+2500,TimeUnit.MILLISECONDS);
  }catch(InterruptedException ignored){}
  finally{
   for(Call c:calls)c.cancel();
   pool.shutdownNow();
  }
  long endNs=Math.min(System.nanoTime(),deadlineNs);
  long steady=steadyBytes.get();
  if(steady>=16384&&endNs>warmupEndNs){
   return Net.mbps(steady,endNs-warmupEndNs);
  }
  long total=totalBytes.get();
  return total>=16384?Net.mbps(total,Math.max(1,System.nanoTime()-startNs)):-1;
 }

 /** Pre-warmed 2-stream sustained upload over 5 seconds (eliminates TLS handshake skew). */
 static double measureUploadAccurate(OkHttpClient client){
  MediaType bin=MediaType.parse("application/octet-stream");
  // Warm up connection pool first so TLS handshake is not counted as upload time.
  try(Response warm=client.newCall(new Request.Builder().url(UPLOAD_URL).post(RequestBody.create(bin,new byte[1024])).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build()).execute()){
   if(!warm.isSuccessful())return -1;
  }catch(Exception e){return -1;}
  int streams=2;
  int chunkSize=512*1024;
  byte[] payload=new byte[chunkSize];
  ExecutorService pool=Executors.newFixedThreadPool(streams);
  AtomicLong uploaded=new AtomicLong();
  long startNs=System.nanoTime();
  long deadlineNs=startNs+TimeUnit.MILLISECONDS.toNanos(UP_MEASURE_MS);
  CountDownLatch latch=new CountDownLatch(streams);
  List<Call> calls=Collections.synchronizedList(new ArrayList<>());
  for(int i=0;i<streams;i++){
   pool.execute(()->{
    try{
     while(System.nanoTime()<deadlineNs){
      RequestBody body=RequestBody.create(bin,payload);
      Request req=new Request.Builder().url(UPLOAD_URL).post(body).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
      Call call=client.newCall(req);
      calls.add(call);
      try(Response r=call.execute()){
       if(!r.isSuccessful())break;
       uploaded.addAndGet(chunkSize);
      }catch(Exception ignored){break;}
      finally{calls.remove(call);}
     }
    }finally{latch.countDown();}
   });
  }
  try{latch.await(UP_MEASURE_MS+4000,TimeUnit.MILLISECONDS);}catch(InterruptedException ignored){}
  finally{for(Call c:calls)c.cancel();pool.shutdownNow();}
  long elapsed=Math.max(1,System.nanoTime()-startNs);
  long total=uploaded.get();
  return total>=16384?Net.mbps(total,elapsed):-1;
 }

 static ProbeResult runSingle(OkHttpClient client,String url,String netType,boolean warmRetry){
  Request req=new Request.Builder().url(url).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  long start=System.nanoTime();
  try(Response r=client.newCall(req).execute()){
   long firstMs=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
   int code=r.code();
   if(code!=204&&code!=200)return new ProbeResult(true,false,-1,netType,url,"HTTP_"+code,"Server returned HTTP "+code);
   long measured=firstMs;
   if(warmRetry){
    long s2=System.nanoTime();
    try(Response r2=client.newCall(req).execute()){
     if(r2.code()==204||r2.code()==200)measured=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-s2));
    }catch(Exception ignored){}
   }
   return new ProbeResult(true,true,measured,netType,url,"","Reachable");
  }catch(Exception e){
   String err=Net.error(e);
   return new ProbeResult(true,false,-1,netType,url,err,err);
  }
 }

 public static Verdict diagnose(ProbeResult direct,ProbeResult vpn,boolean vpnConnected,boolean hasServer,boolean otherVpn){
  if(direct!=null&&"OFFLINE".equals(direct.error)){
   return new Verdict("No internet connection","Your device is offline. Check Wi-Fi or mobile data first.");
  }
  boolean directOk=direct!=null&&direct.ok;
  boolean vpnTested=vpn!=null&&vpn.tested;
  boolean vpnOk=vpn!=null&&vpn.ok;
  if(!directOk&&vpnTested&&!vpnOk){
   return new Verdict("Problem is likely your internet","Both direct internet ("+direct.error+") and VPN ("+vpn.error+") failed. Check your Wi-Fi, mobile data, or ISP connection.");
  }
  if(directOk&&vpnTested&&!vpnOk){
   return new Verdict("Problem is the VPN or server","Your direct internet works ("+direct.latencyMs+" ms), but the VPN failed ("+vpn.error+"). Try another server or update your subscription.");
  }
  if(directOk&&vpnOk){
   return new Verdict("Internet and VPN are working","Direct internet ("+direct.latencyMs+" ms) and VPN ("+vpn.latencyMs+" ms) are both healthy.");
  }
  if(!directOk&&vpnOk){
   return new Verdict("Direct access restricted; VPN works","Direct internet probe failed ("+(direct==null?"NETWORK":direct.error)+"), which can happen on restricted networks, while your VPN is working ("+vpn.latencyMs+" ms).");
  }
  if(directOk&&!vpnTested){
   if(otherVpn)return new Verdict("Direct internet works; another VPN is active","Direct internet responded in "+direct.latencyMs+" ms. Disconnect the other VPN app to test Xenet.");
   return new Verdict("Direct internet is working","Direct internet responded in "+direct.latencyMs+" ms. Connect a VPN in Xenet to compare VPN vs direct speed.");
  }
  return new Verdict("Internet connection failed","Direct internet check failed ("+(direct==null?"NETWORK":direct.error)+"). Check your Wi-Fi or mobile data.");
 }

 public static String formatReport(String version,String serverName,boolean vpnConnected,ProbeResult vpn,ProbeResult direct,Verdict verdict,long timestampMs){
  SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);
  StringBuilder sb=new StringBuilder();
  sb.append("Xenet ").append(version==null?"":version).append(" — Internet & VPN Test Report\n");
  sb.append("Time: ").append(fmt.format(new Date(timestampMs))).append("\n");
  if(verdict!=null){
   sb.append("\nVerdict: ").append(verdict.title).append("\n");
   sb.append(verdict.summary).append("\n");
  }
  if(vpnConnected&&vpn!=null&&vpn.tested){
   sb.append("\n[With VPN]\n");
   if(serverName!=null&&!serverName.isEmpty())sb.append("Server: ").append(serverName).append("\n");
   if(!vpn.isp.isEmpty())sb.append("Exit: ").append(vpn.isp).append("\n");
   if(!vpn.ip.isEmpty())sb.append("IP: ").append(vpn.ip).append("\n");
   sb.append("Status: ").append(vpn.ok?"Working":"Failed ("+vpn.error+")").append("\n");
   if(vpn.latencyMs>=0)sb.append("Ping: ").append(vpn.latencyMs).append(" ms").append(vpn.jitterMs>=0?" (jitter "+vpn.jitterMs+" ms)":"").append("\n");
   if(vpn.downloadMbps>=0)sb.append(String.format(Locale.US,"Download: %.2f Mbps\n",vpn.downloadMbps));
   if(vpn.uploadMbps>=0)sb.append(String.format(Locale.US,"Upload: %.2f Mbps\n",vpn.uploadMbps));
  }else{
   sb.append("\n[With VPN]\nStatus: Not connected (tested direct internet only)\n");
  }
  if(direct!=null){
   sb.append("\n[Without VPN (Direct)]\n");
   sb.append("Network: ").append(direct.networkType).append("\n");
   if(!direct.isp.isEmpty())sb.append("ISP: ").append(direct.isp).append("\n");
   if(!direct.ip.isEmpty())sb.append("IP: ").append(direct.ip).append("\n");
   sb.append("Status: ").append(direct.ok?"Working":"Failed ("+direct.error+")").append("\n");
   if(direct.latencyMs>=0)sb.append("Ping: ").append(direct.latencyMs).append(" ms").append(direct.jitterMs>=0?" (jitter "+direct.jitterMs+" ms)":"").append("\n");
   if(direct.downloadMbps>=0)sb.append(String.format(Locale.US,"Download: %.2f Mbps\n",direct.downloadMbps));
   if(direct.uploadMbps>=0)sb.append(String.format(Locale.US,"Upload: %.2f Mbps\n",direct.uploadMbps));
  }
  return sb.toString().trim();
 }
}
