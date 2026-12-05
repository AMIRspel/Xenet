package app.xenet.client;
import android.content.Context;import android.net.*;import android.os.Build;
import okhttp3.*;import org.json.*;import java.io.*;import java.net.*;import java.text.SimpleDateFormat;import java.util.*;import java.util.concurrent.*;
/** Tests both VPN and direct internet (ping, download, upload) and builds a shareable report. */
public final class NetDiagnostics {
 public static final String DIRECT_PRIMARY="https://cp.cloudflare.com/generate_204";
 public static final String DIRECT_FALLBACK="https://www.gstatic.com/generate_204";
 public static final String DIRECT_HTTP_FALLBACK="http://captive.apple.com/hotspot-detect.html";
 public static final String UPLOAD_URL="https://speed.cloudflare.com/__up";
 private static final int DIAG_DOWN_BYTES=4*1024*1024;
 private static final long DIAG_DOWN_MS=4000;

 public static final class ProbeResult {
  public final boolean ok,tested;
  public final long latencyMs;
  public final double downloadMbps,uploadMbps;
  public final String networkType,endpoint,error,detail;
  public ProbeResult(boolean tested,boolean ok,long latencyMs,String networkType,String endpoint,String error,String detail){
   this(tested,ok,latencyMs,-1,-1,networkType,endpoint,error,detail);
  }
  public ProbeResult(boolean tested,boolean ok,long latencyMs,double downloadMbps,double uploadMbps,String networkType,String endpoint,String error,String detail){
   this.tested=tested;this.ok=ok;this.latencyMs=latencyMs;
   this.downloadMbps=downloadMbps;this.uploadMbps=uploadMbps;
   this.networkType=networkType==null?"":networkType;
   this.endpoint=endpoint==null?"":endpoint;
   this.error=error==null?"":error;
   this.detail=detail==null?"":detail;
  }
  public JSONObject json()throws Exception {
   return Parser.obj("tested",tested,"ok",ok,"latencyMs",latencyMs,"downloadMbps",downloadMbps,"uploadMbps",uploadMbps,"networkType",networkType,"endpoint",endpoint,"error",error,"detail",detail);
  }
  public static ProbeResult from(JSONObject o){
   if(o==null)return new ProbeResult(false,false,-1,"","","","");
   return new ProbeResult(o.optBoolean("tested",false),o.optBoolean("ok",false),o.optLong("latencyMs",-1),o.optDouble("downloadMbps",-1),o.optDouble("uploadMbps",-1),o.optString("networkType"),o.optString("endpoint"),o.optString("error"),o.optString("detail"));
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
  int ioTimeout=Math.max(timeoutMs,4000);
  return Net.CLIENT.newBuilder()
   .proxy(java.net.Proxy.NO_PROXY)
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+4000,TimeUnit.MILLISECONDS)
   .socketFactory(targetNet.getSocketFactory())
   .dns(hostname->{
    InetAddress[] addrs=targetNet.getAllByName(hostname);
    if(addrs==null||addrs.length==0)throw new UnknownHostException(hostname);
    return Arrays.asList(addrs);
   })
   .build();
 }

 private static OkHttpClient proxyClient(int httpPort,int timeoutMs){
  int ioTimeout=Math.max(timeoutMs,4500);
  return Net.CLIENT.newBuilder()
   .proxy(new java.net.Proxy(java.net.Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort)))
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .writeTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+5000,TimeUnit.MILLISECONDS)
   .build();
 }

 /** Probe direct internet bypassing VPN (ping only). */
 public static ProbeResult probeDirect(Context context,int timeoutMs){
  return probeDirectInternal(context,timeoutMs,false);
 }

 /** Full direct internet speed test bypassing VPN (ping + download + upload). */
 public static ProbeResult probeDirectFull(Context context,int timeoutMs){
  return probeDirectInternal(context,timeoutMs,true);
 }

 private static ProbeResult probeDirectInternal(Context context,int timeoutMs,boolean withSpeed){
  PhysicalNet phys=findPhysicalNetwork(context);
  if(phys.network==null){
   return new ProbeResult(true,false,-1,-1,-1,"Offline","","OFFLINE","No active Wi-Fi or mobile network detected.");
  }
  OkHttpClient client=directClient(phys.network,timeoutMs);
  try {
   ProbeResult ping=runDirectPing(client,phys.type);
   if(!ping.ok||!withSpeed)return ping;
   double down=measureDownload(client);
   double up=measureUpload(client);
   return new ProbeResult(true,true,ping.latencyMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 private static ProbeResult runDirectPing(OkHttpClient client,String netType){
  ProbeResult primary=runSingle(client,DIRECT_PRIMARY,netType,true);
  if(primary.ok)return primary;
  ProbeResult second=runSingle(client,DIRECT_FALLBACK,netType,true);
  if(second.ok)return second;
  ProbeResult plain=runSingle(client,DIRECT_HTTP_FALLBACK,netType,false);
  if(plain.ok){
   return new ProbeResult(true,true,plain.latencyMs,netType,plain.endpoint,"","HTTP reachable (HTTPS direct probes failed: "+primary.error+")");
  }
  return primary;
 }

 /** Probe VPN proxy connectivity (ping only). */
 public static ProbeResult probeProxy(int httpPort,int timeoutMs){
  return probeProxyInternal(httpPort,timeoutMs,false);
 }

 /** Full VPN speed test through local Xray HTTP proxy (ping + download + upload). */
 public static ProbeResult probeProxyFull(int httpPort,int timeoutMs){
  return probeProxyInternal(httpPort,timeoutMs,true);
 }

 private static ProbeResult probeProxyInternal(int httpPort,int timeoutMs,boolean withSpeed){
  OkHttpClient client=proxyClient(httpPort,timeoutMs);
  try {
   ProbeResult ping=runSingle(client,Net.PING_URL_PRIMARY,"VPN",true);
   if(!ping.ok){
    ProbeResult second=runSingle(client,Net.PING_URL_FALLBACK,"VPN",true);
    if(second.ok)ping=second;
   }
   if(!ping.ok||!withSpeed)return ping;
   double down=measureDownload(client);
   double up=measureUpload(client);
   return new ProbeResult(true,true,ping.latencyMs,down,up,ping.networkType,ping.endpoint,ping.error,ping.detail);
  } finally {
   client.connectionPool().evictAll();
  }
 }

 static double measureDownload(OkHttpClient client){
  double speed=downloadFrom(client,"https://speed.cloudflare.com/__down?bytes="+DIAG_DOWN_BYTES+"&xenet="+System.nanoTime());
  if(speed>=0)return speed;
  return downloadFrom(client,Net.REAL_FALLBACK_URL);
 }

 private static double downloadFrom(OkHttpClient client,String url){
  Request req=new Request.Builder().url(url).header("Accept-Encoding","identity").header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  Call call=client.newCall(req);
  try(Response r=call.execute()){
   if(r.code()!=200||r.body()==null)return -1;
   long start=System.nanoTime();
   long deadline=start+TimeUnit.MILLISECONDS.toNanos(DIAG_DOWN_MS);
   long count=0;
   try(InputStream in=r.body().byteStream()){
    byte[] buf=new byte[32768];
    while(count<DIAG_DOWN_BYTES&&System.nanoTime()<deadline){
     int n=in.read(buf,0,(int)Math.min(buf.length,DIAG_DOWN_BYTES-count));
     if(n<0)break;
     count+=n;
    }
   }
   long elapsed=System.nanoTime()-start;
   return Net.mbps(count,elapsed);
  }catch(Exception e){
   return -1;
  }finally{
   call.cancel();
  }
 }

 static double measureUpload(OkHttpClient client){
  MediaType bin=MediaType.parse("application/octet-stream");
  double first=uploadBytes(client,bin,512*1024);
  if(first<0)return -1;
  if(first>=6.0){
   double sustained=uploadBytes(client,bin,2*1024*1024);
   if(sustained>=0)return sustained;
  }
  return first;
 }

 private static double uploadBytes(OkHttpClient client,MediaType bin,int size){
  byte[] payload=new byte[size];
  RequestBody body=RequestBody.create(bin,payload);
  Request req=new Request.Builder().url(UPLOAD_URL).post(body).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  Call call=client.newCall(req);
  long start=System.nanoTime();
  try(Response r=call.execute()){
   long elapsed=System.nanoTime()-start;
   if(!r.isSuccessful())return -1;
   return Net.mbps(size,elapsed);
  }catch(Exception e){
   return -1;
  }finally{
   call.cancel();
  }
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

 /** Pure diagnostic verdict combining direct (without VPN) and VPN probe results. */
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

 /** Formats a clean, shareable plain-text speed & diagnostics report for clipboard copy. */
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
   sb.append("Status: ").append(vpn.ok?"Working":"Failed ("+vpn.error+")").append("\n");
   if(vpn.latencyMs>=0)sb.append("Ping: ").append(vpn.latencyMs).append(" ms\n");
   if(vpn.downloadMbps>=0)sb.append(String.format(Locale.US,"Download: %.2f Mbps\n",vpn.downloadMbps));
   if(vpn.uploadMbps>=0)sb.append(String.format(Locale.US,"Upload: %.2f Mbps\n",vpn.uploadMbps));
  }else{
   sb.append("\n[With VPN]\nStatus: Not connected (tested direct internet only)\n");
  }
  if(direct!=null){
   sb.append("\n[Without VPN (Direct)]\n");
   sb.append("Network: ").append(direct.networkType).append("\n");
   sb.append("Status: ").append(direct.ok?"Working":"Failed ("+direct.error+")").append("\n");
   if(direct.latencyMs>=0)sb.append("Ping: ").append(direct.latencyMs).append(" ms\n");
   if(direct.downloadMbps>=0)sb.append(String.format(Locale.US,"Download: %.2f Mbps\n",direct.downloadMbps));
   if(direct.uploadMbps>=0)sb.append(String.format(Locale.US,"Upload: %.2f Mbps\n",direct.uploadMbps));
  }
  return sb.toString().trim();
 }
}
