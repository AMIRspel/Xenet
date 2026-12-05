package app.xenet.client;
import android.content.Context;import android.net.*;import android.os.Build;
import okhttp3.*;import org.json.*;import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.*;
/** Tests both direct internet (without VPN) and VPN connectivity to isolate network vs VPN issues. */
public final class NetDiagnostics {
 public static final String DIRECT_PRIMARY="https://cp.cloudflare.com/generate_204";
 public static final String DIRECT_FALLBACK="https://www.gstatic.com/generate_204";
 public static final String DIRECT_HTTP_FALLBACK="http://captive.apple.com/hotspot-detect.html";

 public static final class ProbeResult {
  public final boolean ok,tested;
  public final long latencyMs;
  public final String networkType,endpoint,error,detail;
  public ProbeResult(boolean tested,boolean ok,long latencyMs,String networkType,String endpoint,String error,String detail){
   this.tested=tested;this.ok=ok;this.latencyMs=latencyMs;
   this.networkType=networkType==null?"":networkType;
   this.endpoint=endpoint==null?"":endpoint;
   this.error=error==null?"":error;
   this.detail=detail==null?"":detail;
  }
  public JSONObject json()throws Exception {
   return Parser.obj("tested",tested,"ok",ok,"latencyMs",latencyMs,"networkType",networkType,"endpoint",endpoint,"error",error,"detail",detail);
  }
  public static ProbeResult from(JSONObject o){
   if(o==null)return new ProbeResult(false,false,-1,"","","","");
   return new ProbeResult(o.optBoolean("tested",false),o.optBoolean("ok",false),o.optLong("latencyMs",-1),o.optString("networkType"),o.optString("endpoint"),o.optString("error"),o.optString("detail"));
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

 /** Probe direct internet bypassing VPN via the active physical Network. */
 public static ProbeResult probeDirect(Context context,int timeoutMs){
  ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
  Network physical=null;
  String netType="Offline";
  if(cm!=null){
   Network fallback=null;String fallbackType="Network";
   for(Network n:cm.getAllNetworks()){
    NetworkCapabilities c=cm.getNetworkCapabilities(n);
    if(c==null||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
    String type=c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile data":c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"Network";
    boolean validated=Build.VERSION.SDK_INT>=23&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    if(validated){physical=n;netType=type;break;}
    if(fallback==null){fallback=n;fallbackType=type;}
   }
   if(physical==null&&fallback!=null){physical=fallback;netType=fallbackType;}
  }
  if(physical==null){
   return new ProbeResult(true,false,-1,"Offline","","OFFLINE","No active Wi-Fi or mobile network detected.");
  }
  final Network targetNet=physical;
  int ioTimeout=Math.max(timeoutMs,3500);
  OkHttpClient.Builder builder=Net.CLIENT.newBuilder()
   .proxy(java.net.Proxy.NO_PROXY)
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+2000,TimeUnit.MILLISECONDS)
   .socketFactory(targetNet.getSocketFactory())
   .dns(hostname->{
    InetAddress[] addrs=targetNet.getAllByName(hostname);
    if(addrs==null||addrs.length==0)throw new UnknownHostException(hostname);
    return Arrays.asList(addrs);
   });
  OkHttpClient client=builder.build();
  try {
   ProbeResult primary=runSingle(client,DIRECT_PRIMARY,netType,true);
   if(primary.ok)return primary;
   ProbeResult second=runSingle(client,DIRECT_FALLBACK,netType,true);
   if(second.ok)return second;
   ProbeResult plain=runSingle(client,DIRECT_HTTP_FALLBACK,netType,false);
   if(plain.ok){
    return new ProbeResult(true,true,plain.latencyMs,netType,plain.endpoint,"","HTTP reachable (HTTPS direct probes failed: "+primary.error+")");
   }
   return primary;
  } finally {
   client.connectionPool().evictAll();
  }
 }

 /** Probe internet through a local Xray HTTP proxy port (active VPN or temporary core). */
 public static ProbeResult probeProxy(int httpPort,int timeoutMs){
  int ioTimeout=Math.max(timeoutMs,4000);
  OkHttpClient client=Net.CLIENT.newBuilder()
   .proxy(new java.net.Proxy(java.net.Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort)))
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(ioTimeout+2500,TimeUnit.MILLISECONDS)
   .build();
  try {
   ProbeResult primary=runSingle(client,Net.PING_URL_PRIMARY,"VPN",true);
   if(primary.ok)return primary;
   ProbeResult second=runSingle(client,Net.PING_URL_FALLBACK,"VPN",true);
   if(second.ok)return second;
   return primary;
  } finally {
   client.connectionPool().evictAll();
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
   if(!hasServer)return new Verdict("Direct internet is working","Direct internet responded in "+direct.latencyMs+" ms. Add and select a server to test VPN.");
   return new Verdict("Direct internet is working","Direct internet responded in "+direct.latencyMs+" ms. Connect or stop the active test to check VPN.");
  }
  return new Verdict("Internet connection failed","Direct internet check failed ("+(direct==null?"NETWORK":direct.error)+"). Check your Wi-Fi or mobile data.");
 }
}
