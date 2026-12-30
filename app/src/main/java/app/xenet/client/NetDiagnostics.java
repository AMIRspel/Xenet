package app.xenet.client;
import android.content.Context;import android.net.*;import android.os.Build;
import okhttp3.*;import org.json.*;import java.io.*;import java.net.*;import java.text.SimpleDateFormat;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** Accurate Cloudflare-based speed & connectivity test (body-timed download, warm upload, median ping/jitter, IP/ISP). */
public final class NetDiagnostics {
 public static final String CF_PING_URL="https://speed.cloudflare.com/__down?bytes=0";
 public static final String DIRECT_PRIMARY="https://cp.cloudflare.com/generate_204";
 public static final String DIRECT_FALLBACK="https://www.gstatic.com/generate_204";
 public static final String DIRECT_HTTP_FALLBACK="http://captive.apple.com/hotspot-detect.html";
 public static final String UPLOAD_URL="https://speed.cloudflare.com/__up";
 public static final String META_URL="https://speed.cloudflare.com/meta";

 // Pin the origin to the physical network selected before VPN startup.
 static Call countryCall(Context context,int port){
  OkHttpClient client;
  if(port==0){
   Network network=findPhysicalNetwork(context).network;
   if(network==null)return null;
   client=directClient(network,5000);
  }else client=proxyClient(port,5000);
  return client.newBuilder().callTimeout(5,TimeUnit.SECONDS).followRedirects(false)
   .connectionPool(new ConnectionPool()).build().newCall(new Request.Builder().url(META_URL).build());
 }

 public interface ProgressListener { void onStage(String stage); }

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
  int ioTimeout=Math.max(timeoutMs,8000);
  return Net.CLIENT.newBuilder()
   .proxy(java.net.Proxy.NO_PROXY)
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+15000,TimeUnit.MILLISECONDS)
   .socketFactory(targetNet.getSocketFactory())
   .dns(hostname->{
    InetAddress[] addrs=targetNet.getAllByName(hostname);
    if(addrs==null||addrs.length==0)throw new UnknownHostException(hostname);
    return Arrays.asList(addrs);
   })
   .build();
 }

 private static OkHttpClient proxyClient(int httpPort,int timeoutMs){
  int ioTimeout=Math.max(timeoutMs,8000);
  return Net.CLIENT.newBuilder()
   .proxy(new java.net.Proxy(java.net.Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort)))
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+15000,TimeUnit.MILLISECONDS)
   .build();
 }

 public static ProbeResult probeDirect(Context context,int timeoutMs){return probeDirectInternal(context,timeoutMs,false,null,null);}
 public static ProbeResult probeDirectFull(Context context,int timeoutMs){return probeDirectInternal(context,timeoutMs,true,null,null);}
 public static ProbeResult probeDirectFull(Context context,int timeoutMs,AtomicBoolean cancelled,ProgressListener listener){return probeDirectInternal(context,timeoutMs,true,cancelled,listener);}

 private static void emit(ProgressListener l,String s){if(l!=null)l.onStage(s);}
 private static boolean isCancelled(AtomicBoolean c){return c!=null&&c.get();}

 private static ProbeResult probeDirectInternal(Context context,int timeoutMs,boolean withSpeed,AtomicBoolean cancelled,ProgressListener listener){
  PhysicalNet phys=findPhysicalNetwork(context);
  if(phys.network==null){
   return new ProbeResult(true,false,-1,-1,-1,-1,"Offline","","OFFLINE","No active Wi-Fi or mobile network detected.","","");
  }
  OkHttpClient client=directClient(phys.network,timeoutMs);
  try {
   emit(listener,"Direct · Measuring ping & jitter…");
   ProbeResult ping=runDirectPing(client,phys.type);
   if(!ping.ok||!withSpeed||isCancelled(cancelled))return ping;
   String[] meta=fetchMeta(client);
   if(isCancelled(cancelled))return ping;
   emit(listener,"Direct · Measuring download speed…");
   double down=measureDownloadAccurate(client,cancelled);
   if(isCancelled(cancelled))return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,-1,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
   emit(listener,"Direct · Measuring upload speed…");
   double up=measureUploadAccurate(client,ping.latencyMs,cancelled);
   return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 private static ProbeResult runDirectPing(OkHttpClient client,String netType){
  ProbeResult cf=runMedianPing(client,CF_PING_URL,netType);
  if(cf.ok)return cf;
  ProbeResult primary=runMedianPing(client,DIRECT_PRIMARY,netType);
  if(primary.ok)return primary;
  ProbeResult second=runMedianPing(client,DIRECT_FALLBACK,netType);
  if(second.ok)return second;
  ProbeResult plain=runSingle(client,DIRECT_HTTP_FALLBACK,netType,false);
  if(plain.ok){
   return new ProbeResult(true,true,plain.latencyMs,-1,-1,-1,netType,plain.endpoint,"","HTTP reachable (HTTPS direct probes failed: "+cf.error+")","","");
  }
  return cf;
 }

 public static ProbeResult probeProxy(int httpPort,int timeoutMs){return probeProxyInternal(httpPort,timeoutMs,false,null,null);}
 public static ProbeResult probeProxyFull(int httpPort,int timeoutMs){return probeProxyInternal(httpPort,timeoutMs,true,null,null);}
 public static ProbeResult probeProxyFull(int httpPort,int timeoutMs,AtomicBoolean cancelled,ProgressListener listener){return probeProxyInternal(httpPort,timeoutMs,true,cancelled,listener);}

 private static ProbeResult probeProxyInternal(int httpPort,int timeoutMs,boolean withSpeed,AtomicBoolean cancelled,ProgressListener listener){
  OkHttpClient client=proxyClient(httpPort,timeoutMs);
  try {
   emit(listener,"VPN · Measuring ping & jitter…");
   ProbeResult ping=runMedianPing(client,CF_PING_URL,"VPN");
   if(!ping.ok){
    ProbeResult second=runMedianPing(client,Net.PING_URL_PRIMARY,"VPN");
    if(second.ok)ping=second;
   }
   if(!ping.ok||!withSpeed||isCancelled(cancelled))return ping;
   String[] meta=fetchMeta(client);
   if(isCancelled(cancelled))return ping;
   emit(listener,"VPN · Measuring download speed…");
   double down=measureDownloadAccurate(client,cancelled);
   if(isCancelled(cancelled))return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,-1,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
   emit(listener,"VPN · Measuring upload speed…");
   double up=measureUploadAccurate(client,ping.latencyMs,cancelled);
   return new ProbeResult(true,true,ping.latencyMs,ping.jitterMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail,meta[0],meta[1]);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 private static String[] fetchMeta(OkHttpClient client){
  Request req=new Request.Builder().url(META_URL).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  try(Response r=client.newCall(req).execute()){
   if(!r.isSuccessful()||r.body()==null)return new String[]{"",""};
   JSONObject o=new JSONObject(new String(Store.read(r.body().byteStream(),65536),"UTF-8"));
   String ip=o.optString("clientIp","");
   String country=o.optString("country","");
   String city=o.optString("city","");
   String org=o.optString("asOrganization","");
   StringBuilder loc=new StringBuilder();
   if(!country.isEmpty())loc.append(country);
   if(!city.isEmpty()){if(loc.length()>0)loc.append(" (");loc.append(city);if(!country.isEmpty())loc.append(")");}
   if(!org.isEmpty()){if(loc.length()>0)loc.append(" · ");loc.append(org);}
   return new String[]{ip,loc.toString()};
  }catch(Exception ignored){return new String[]{"",""};}
 }

 /** 1 warmup + 5 measured samples on keep-alive connection -> accurate median ping & jitter. */
 static ProbeResult runMedianPing(OkHttpClient client,String url,String netType){
  Request req=new Request.Builder().url(url).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  long warmMs;
  long t0=System.nanoTime();
  try(Response r=client.newCall(req).execute()){
   warmMs=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-t0));
   if(r.code()!=204&&r.code()!=200)return new ProbeResult(true,false,-1,netType,url,"HTTP_"+r.code(),"Server returned HTTP "+r.code());
   if(r.body()!=null)r.body().close();
  }catch(Exception e){
   String err=Net.error(e);
   return new ProbeResult(true,false,-1,netType,url,err,err);
  }
  List<Long> samples=new ArrayList<>(5);
  for(int i=0;i<5;i++){
   long s=System.nanoTime();
   try(Response r=client.newCall(req).execute()){
    if(r.code()==204||r.code()==200){
     if(r.body()!=null)r.body().close();
     samples.add(Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-s)));
    }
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

 /** Progressive Cloudflare Speed Test download: timer starts ONLY after first body byte arrives! */
 static double measureDownloadAccurate(OkHttpClient client,AtomicBoolean cancelled){
  // Stage 1: quick 1 MiB probe to determine link speed tier
  double probe=downloadSingleBodyTimed(client,"https://speed.cloudflare.com/__down?bytes=1048576&xenet="+System.nanoTime(),1048576,4000,cancelled);
  if(isCancelled(cancelled))return probe;
  if(probe<0){
   // Fallback to CacheFly if Cloudflare download is blocked
   return runBodyTimedParallelDownload(client,2,Net.REAL_FALLBACK_URL+"?xenet=",8*1024*1024,6000,cancelled);
  }
  int streams=probe<4.0?1:(probe<15.0?2:3);
  int perStreamBytes=probe<4.0?(2*1024*1024):(probe<15.0?(6*1024*1024):(probe<50.0?(16*1024*1024):(32*1024*1024)));
  double sustained=runBodyTimedParallelDownload(client,streams,"https://speed.cloudflare.com/__down?bytes="+perStreamBytes+"&xenet=",perStreamBytes,6000,cancelled);
  return sustained>=0?sustained:probe;
 }

 private static double downloadSingleBodyTimed(OkHttpClient client,String url,int maxBytes,long maxMs,AtomicBoolean cancelled){
  Request req=new Request.Builder().url(url).header("Accept-Encoding","identity").header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  Call call=client.newCall(req);
  try(Response r=call.execute()){
   if(r.code()!=200||r.body()==null)return -1;
   long bodyStart=0,lastByte=0,count=0;
   try(InputStream in=r.body().byteStream()){
    byte[] buf=new byte[32768];
    while(count<maxBytes&&!isCancelled(cancelled)){
     int n=in.read(buf,0,(int)Math.min(buf.length,maxBytes-count));
     if(n<0)break;
     long now=System.nanoTime();
     if(bodyStart==0)bodyStart=now;
     lastByte=now;
     count+=n;
     if(now-bodyStart>=TimeUnit.MILLISECONDS.toNanos(maxMs))break;
    }
   }
   long elapsed=lastByte-bodyStart;
   return count>=16384&&elapsed>0?Net.mbps(count,elapsed):-1;
  }catch(Exception e){return -1;}
  finally{call.cancel();}
 }

 private static double runBodyTimedParallelDownload(OkHttpClient client,int streams,String urlPrefix,int perStreamBytes,long maxBodyMs,AtomicBoolean cancelled){
  ExecutorService pool=Executors.newFixedThreadPool(streams);
  AtomicLong firstByteNs=new AtomicLong(0),lastByteNs=new AtomicLong(0),steadyBytes=new AtomicLong(0),totalBytes=new AtomicLong(0);
  long rampNs=TimeUnit.MILLISECONDS.toNanos(500);
  long windowNs=TimeUnit.MILLISECONDS.toNanos(maxBodyMs);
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
      long localRead=0;
      while(localRead<perStreamBytes&&!isCancelled(cancelled)){
       int n=in.read(buf);
       if(n<0)break;
       long now=System.nanoTime();
       firstByteNs.compareAndSet(0,now);
       long fb=firstByteNs.get();
       if(now-fb>windowNs)break;
       localRead+=n;
       totalBytes.addAndGet(n);
       if(now-fb>=rampNs)steadyBytes.addAndGet(n);
       lastByteNs.set(now);
      }
     }
    }catch(Exception ignored){}
    finally{call.cancel();latch.countDown();}
   });
  }
  try{latch.await(maxBodyMs+9000,TimeUnit.MILLISECONDS);}catch(InterruptedException ignored){}
  finally{for(Call c:calls)c.cancel();pool.shutdownNow();}
  long fb=firstByteNs.get(),lb=lastByteNs.get();
  if(fb==0||lb<=fb)return -1;
  long steady=steadyBytes.get();
  long steadyElapsed=lb-(fb+rampNs);
  if(steady>=32768&&steadyElapsed>=TimeUnit.MILLISECONDS.toNanos(500)){
   return Net.mbps(steady,steadyElapsed);
  }
  long total=totalBytes.get();
  return total>=16384?Net.mbps(total,lb-fb):-1;
 }

 /** Pre-warmed progressive Cloudflare upload with RTT compensation. */
 static double measureUploadAccurate(OkHttpClient client,long medianPingMs,AtomicBoolean cancelled){
  MediaType bin=MediaType.parse("application/octet-stream");
  // Warm up keep-alive socket so TCP + TLS handshake is excluded
  try(Response warm=client.newCall(new Request.Builder().url(UPLOAD_URL).post(RequestBody.create(bin,new byte[32*1024])).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build()).execute()){
   if(!warm.isSuccessful())return -1;
  }catch(Exception e){return -1;}
  if(isCancelled(cancelled))return -1;
  // Probe with 256 KiB
  double probe=uploadTimed(client,bin,256*1024,medianPingMs);
  if(probe<0||isCancelled(cancelled))return probe;
  int chunk=probe<2.0?(512*1024):(probe<8.0?(1024*1024):(2*1024*1024));
  double run1=uploadTimed(client,bin,chunk,medianPingMs);
  if(isCancelled(cancelled))return run1>=0?run1:probe;
  double run2=uploadTimed(client,bin,chunk,medianPingMs);
  if(run1>=0&&run2>=0)return (run1+run2)/2.0;
  if(run1>=0)return run1;
  if(run2>=0)return run2;
  return probe;
 }

 private static double uploadTimed(OkHttpClient client,MediaType bin,int size,long medianPingMs){
  byte[] payload=new byte[size];
  RequestBody body=RequestBody.create(bin,payload);
  Request req=new Request.Builder().url(UPLOAD_URL).post(body).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  Call call=client.newCall(req);
  long start=System.nanoTime();
  try(Response r=call.execute()){
   long elapsed=System.nanoTime()-start;
   if(!r.isSuccessful())return -1;
   // Subtract half RTT (response ACK transit) without ever making elapsed too small
   long rttComp=medianPingMs>0?TimeUnit.MILLISECONDS.toNanos(medianPingMs/2):0;
   long netElapsed=elapsed>rttComp*2?elapsed-rttComp:elapsed;
   return Net.mbps(size,Math.max(1,netElapsed));
  }catch(Exception e){return -1;}
  finally{call.cancel();}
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
  sb.append("Xenet ").append(version==null?"":version).append(" — Cloudflare Speed & Network Report\n");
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
