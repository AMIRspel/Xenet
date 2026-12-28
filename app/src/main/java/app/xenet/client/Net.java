package app.xenet.client;
import okhttp3.*;import org.json.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public final class Net {
 public static final int BYTES=2*1024*1024;public static final long BODY_MS=4000;
 public static final String PING_URL_PRIMARY="https://www.gstatic.com/generate_204";
 public static final String PING_URL_FALLBACK="https://cp.cloudflare.com/generate_204";
 public static final String PING_URL_ANDROID="https://connectivitycheck.android.com/generate_204";
 public static String resolvePingUrl(String key){
  if("cloudflare".equals(key))return PING_URL_FALLBACK;
  if("android".equals(key))return PING_URL_ANDROID;
  return PING_URL_PRIMARY;
 }
 private static final String RANGE_DOWNLOAD_URL="https://proof.ovh.net/files/10Mb.dat";
 public static final String REAL_FALLBACK_URL="https://cachefly.cachefly.net/10mb.test";
 public static final OkHttpClient CLIENT=new OkHttpClient.Builder().protocols(Collections.singletonList(Protocol.HTTP_1_1)).connectTimeout(7,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
 public static final class SubPayload {
  public final String body, title;public final SubMeta meta;
  public SubPayload(String body,SubMeta meta){this(body,meta,"");}
  public SubPayload(String body,SubMeta meta,String title){this.body=body;this.meta=meta==null?new SubMeta(0,0,0,0):meta;this.title=title==null?"":title.trim();}
 }
 static String subscriptionHost(String raw){
  HttpUrl url=raw==null?null:HttpUrl.parse(raw);
  return url==null?"Private link":url.host();
 }
 private static String limitTitle(String value,int limit){
  if(value.codePointCount(0,value.length())<=limit)return value;
  return value.substring(0,value.offsetByCodePoints(0,limit)).trim();
 }
 static String decodeProfileTitle(String raw){
  if(raw==null)return "";
  String s=raw.trim();
  if(s.isEmpty())return "";
  if(s.regionMatches(true,0,"base64:",0,7)){
   try{
    s=Codec.b64(s.substring(7).trim()).trim();
   }catch(Exception ignored){return "";}
  }
  s=s.replaceAll("[\\r\\n]+"," ").trim();
  return limitTitle(s,64);
 }
 public static String autoSubscriptionName(String url){
  if(url==null||url.trim().isEmpty())return "Subscription";
  try{
   HttpUrl u=HttpUrl.parse(url.trim());
   if(u!=null){
    String frag=u.fragment();
    if(frag!=null&&!frag.trim().isEmpty()){
     String clean=frag.trim();
     return limitTitle(clean,48);
    }
    String host=u.host();
    if(host!=null&&!host.isEmpty()){
     if(host.startsWith("www."))host=host.substring(4);
     return host;
    }
   }
  }catch(Exception ignored){}
  return "Subscription";
 }
 public static String subscription(String url)throws Exception {return subscription(url,0);}
 public static String subscription(String url,int proxyPort)throws Exception {return subscriptionPayload(url,proxyPort).body;}
 public static SubPayload subscriptionPayload(String url,int proxyPort)throws Exception {
  if(proxyPort<0||proxyPort>65535)throw new IllegalArgumentException("BAD_PORT");
  OkHttpClient transport=proxyPort>0?CLIENT.newBuilder().proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",proxyPort))).build():CLIENT;
  HttpUrl current=subscriptionUrl(url);long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);
  Set<String> visited=new HashSet<>();
  for(int hop=0;hop<=5;hop++){
   if(!visited.add(current.toString()))throw new IOException("REDIRECT_LOOP");
   long remaining=TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime());if(remaining<=0)throw new SocketTimeoutException();
   OkHttpClient fetcher=transport.newBuilder().callTimeout(remaining,TimeUnit.MILLISECONDS).build();
   Request req=new Request.Builder().url(current).header("User-Agent","Xenet/1.6").header("Accept","text/plain, application/json, */*").header("Cache-Control","no-cache").build();
   try(Response r=fetcher.newCall(req).execute()){
    if(Arrays.asList(301,302,303,307,308).contains(r.code())){String location=r.header("Location");HttpUrl next=redirectTarget(current,location);if(hop==5)throw new IOException("TOO_MANY_REDIRECTS");current=next;continue;}
    if(!r.isSuccessful()||r.body()==null)throw new IOException("HTTP_"+r.code());
    SubMeta meta=SubMeta.parse(r.header("Subscription-Userinfo"));
    String title=decodeProfileTitle(r.header("Profile-Title"));
    String value=new String(Store.read(r.body().byteStream(),2*1024*1024),"UTF-8");if(value.startsWith("\uFEFF"))value=value.substring(1);value=value.trim();
    if(value.toLowerCase(Locale.ROOT).startsWith("<!doctype html")||value.toLowerCase(Locale.ROOT).startsWith("<html"))throw new IOException("SUBSCRIPTION_HTML");return new SubPayload(value,meta,title);
   }
  }throw new IOException("TOO_MANY_REDIRECTS");
 }
 static HttpUrl redirectTarget(HttpUrl from,String location)throws IOException{HttpUrl next=location==null?null:from.resolve(location);if(next==null)throw new IOException("BAD_REDIRECT");next=subscriptionUrl(next.toString());if(from.isHttps()&&!next.isHttps())throw new IOException("HTTPS_DOWNGRADE");return next;}
 static HttpUrl subscriptionUrl(String url){HttpUrl u=HttpUrl.parse(url);if(u==null||!(u.scheme().equals("http")||u.scheme().equals("https"))||!u.username().isEmpty()||!u.password().isEmpty())throw new IllegalArgumentException("BAD_URL");return u;}
 public static String error(Throwable e){if(e instanceof javax.net.ssl.SSLException)return "TLS";if(e instanceof SocketTimeoutException||e instanceof InterruptedIOException)return "TIMEOUT";if(e instanceof UnknownHostException)return "DNS";String m=e.getMessage();if(m!=null&&m.matches("[A-Z0-9_]{1,48}"))return m;return "NETWORK";}
 public static final class Result {
  int jitter=-1,loss=-1;
  public final String id,kind,error;public final long ping,bytes,testedAt;public final double mbps;
  Result(String id,long ping,long bytes,double mbps,String error){this(id,"",ping,bytes,mbps,error,System.currentTimeMillis());}
  Result(String id,String kind,long ping,long bytes,double mbps,String error,long testedAt){this.id=id;this.kind=kind==null?"":kind;this.ping=ping;this.bytes=bytes;this.mbps=mbps;this.error=error==null?"":error;this.testedAt=testedAt;}
  public JSONObject json()throws Exception{return Parser.obj("id",id,"kind",kind,"ping",ping,"mbps",mbps,"bytes",bytes,"error",error,"testedAt",testedAt,"jitter",jitter,"loss",loss);}
  public static Result from(JSONObject o){return new Result(o.optString("id"),o.optString("kind"),o.optLong("ping",-1),o.optLong("bytes",0),o.optDouble("mbps",-1),o.optString("error"),o.optLong("testedAt",0));}
 }
 public static double mbps(long bytes,long nanos){return bytes<16384||nanos<=0?-1:bytes*8000.0/nanos;}
 /** Real proxy HTTP delay test through local Xray HTTP inbound. */
 public static Result pingThroughProxy(Profile p,int httpPort,int timeoutMs,Tasks tasks,Tasks.Job job)throws Exception {
  return pingThroughProxy(p,httpPort,timeoutMs,"gstatic",tasks,job);
 }
 public static Result pingThroughProxy(Profile p,int httpPort,int timeoutMs,String pingUrlKey,Tasks tasks,Tasks.Job job)throws Exception {
  String primary=resolvePingUrl(pingUrlKey);
  String fallback=primary.equals(PING_URL_FALLBACK)?PING_URL_PRIMARY:PING_URL_FALLBACK;
  Result r=pingAt(p,httpPort,timeoutMs,tasks,job,primary);
  if(r.error.startsWith("HTTP_")||r.error.equals("RESPONSE")||r.error.equals("DNS")||r.error.equals("TLS")){
   job.check();
   Result fb=pingAt(p,httpPort,timeoutMs,tasks,job,fallback);
   if(fb.error.isEmpty())return fb;
  }
  return r;
 }
 /** Package-private endpoint injection for host transport tests. */
 static Result pingAt(Profile p,int httpPort,int timeoutMs,Tasks tasks,Tasks.Job job,String endpoint)throws Exception {
  job.check();
  int ioTimeout=Math.max(timeoutMs,2000);
  int callTimeout=Math.max(ioTimeout+2000,4500);
  OkHttpClient client=CLIENT.newBuilder()
   .connectionPool(new ConnectionPool())
   .proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort)))
   .connectTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .readTimeout(ioTimeout,TimeUnit.MILLISECONDS)
   .callTimeout(callTimeout,TimeUnit.MILLISECONDS)
   .build();
  try {
   long firstMs=executeProbe(client,endpoint,tasks,job);
   // Measure a warm steady-state RTT on the same keep-alive connection when possible.
   long measured=firstMs;
   try {
    job.check();
    long warmMs=executeProbe(client,endpoint,tasks,job);
    if(warmMs>=0)measured=warmMs;
   } catch(InterruptedException e){throw e;}
   catch(Exception ignored){/* keep valid firstMs */}
   return new Result(p.id,EngineService.PING,measured,0,-1,"",System.currentTimeMillis());
  } catch(InterruptedException e){throw e;}
  catch(Exception e){
   job.check();
   return new Result(p.id,EngineService.PING,-1,0,-1,error(e),System.currentTimeMillis());
  } finally {
   tasks.hook(job,null);
   client.connectionPool().evictAll();
  }
 }
 private static long executeProbe(OkHttpClient client,String endpoint,Tasks tasks,Tasks.Job job)throws Exception {
  job.check();
  Request req=new Request.Builder().url(endpoint).header("Cache-Control","no-store").header("User-Agent","Xenet/1.0").build();
  Call call=client.newCall(req);
  tasks.hook(job,call::cancel);
  long start=System.nanoTime();
  try(Response r=call.execute()){
   job.check();
   long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
   int code=r.code();
   if(code!=204&&(code!=200||r.body()==null||!r.body().source().exhausted()))throw new IOException("HTTP_"+code);
   return Math.max(1,elapsed);
  } finally {
   tasks.hook(job,null);
   call.cancel();
  }
 }
 public static Result measure(Profile p,int httpPort,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer)throws Exception {
  return measure(p,httpPort,4000,tasks,job,timer);
 }
 public static Result measure(Profile p,int httpPort,int pingTimeoutMs,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer)throws Exception {
  return measure(p,httpPort,pingTimeoutMs,"gstatic",tasks,job,timer);
 }
 public static Result measure(Profile p,int httpPort,int pingTimeoutMs,String pingUrl,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer)throws Exception {
  return measure(p,httpPort,pingTimeoutMs,pingUrl,tasks,job,timer,null);
 }
 static Result measure(Profile p,int httpPort,int pingTimeoutMs,String pingUrl,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,Semaphore downloads)throws Exception {
  boolean smart=downloads!=null;
  Result probe=pingThroughProxy(p,httpPort,smart?pingTimeoutMs:Math.max(pingTimeoutMs,4000),pingUrl,tasks,job);
  int limit=smart?BYTES/2:BYTES;
  long duration=smart?BODY_MS/2:BODY_MS;
  String url="https://speed.cloudflare.com/__down?bytes="+limit+"&xenet="+System.nanoTime();
  if(smart)downloads.acquire();
  try{
   return downloadThroughProxy(p,httpPort,tasks,job,timer,probe,url,RANGE_DOWNLOAD_URL,limit,duration);
  }finally{if(smart)downloads.release();}
 }
 static Result downloadThroughProxy(Profile p,int httpPort,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,Result probe,String primary,String alternate,int limit,long duration)throws Exception {
  Result speed=measureBounded(p,httpPort,tasks,job,timer,primary,limit,duration);
  if(!speed.error.isEmpty()){
   speed=measureBounded(p,httpPort,tasks,job,timer,alternate,limit,duration);
  }
  job.check();
  if(speed.mbps<=0){
   // A rejected download is not evidence of connectivity. Keep only a verified ping.
   return new Result(p.id,EngineService.REAL,probe.ping,0,-1,probe.ping>=0?"":probe.error,System.currentTimeMillis());
  }
  long finalPing=probe.ping>=0?probe.ping:speed.ping;
  return new Result(p.id,EngineService.REAL,finalPing,speed.bytes,speed.mbps,"",System.currentTimeMillis());
 }
 // A usable speed measurement always outranks a ping-only fallback.
 static double rankMeasured(Result r){
  if(r.ping<0||!r.error.isEmpty())return Double.NEGATIVE_INFINITY;
  double value=smartScore(r.ping,r.mbps);
  return value>0?value:-Math.max(1,r.ping);
 }
 /** Live test score: rewards higher download speed and penalizes higher latency. */
 public static double smartScore(long pingMs,double mbps){
  if(mbps<=0||Double.isNaN(mbps)||Double.isInfinite(mbps))return -1;
  double p=pingMs<0?300.0:Math.max(1.0,pingMs);
  return mbps/(1.0+p/250.0);
 }
 /** Package-private endpoint injection for host transport tests, never exposed in UI. */
 static Result measureAt(Profile p,int httpPort,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,String endpoint)throws Exception {
  return measureBounded(p,httpPort,tasks,job,timer,endpoint,BYTES,BODY_MS);
 }
 private static Result measureBounded(Profile p,int httpPort,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,String endpoint,int maxBytes,long maxMs)throws Exception {
  job.check();
  OkHttpClient client=CLIENT.newBuilder()
   .connectionPool(new ConnectionPool())
   .callTimeout(maxMs+4000,TimeUnit.MILLISECONDS)
   .proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",httpPort))).build();
  Request.Builder request=new Request.Builder().url(endpoint)
   .header("Accept-Encoding","identity").header("Cache-Control","no-store");
  if(RANGE_DOWNLOAD_URL.equals(endpoint))request.header("Range","bytes=0-"+(maxBytes-1));
  Call call=client.newCall(request.build());
  tasks.hook(job,call::cancel);
  long start=System.nanoTime(),bodyStart=0,count=0,ping=-1;
  AtomicBoolean deadline=new AtomicBoolean();
  ScheduledFuture<?> cutoff=null;
  try(Response r=call.execute()){
   job.check();
   ping=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
   if(r.code()!=200&&r.code()!=206)throw new IOException("HTTP_"+r.code());
   String ct=r.header("Content-Type","").toLowerCase(Locale.ROOT);
   if(r.body()==null||!(ct.startsWith("application/octet-stream")||
       ct.startsWith("binary/octet-stream")||ct.startsWith("application/x-binary")))throw new IOException("RESPONSE");
   bodyStart=System.nanoTime();cutoff=timer.schedule(()->{deadline.set(true);call.cancel();},maxMs,TimeUnit.MILLISECONDS);
   try(InputStream in=r.body().byteStream()){byte[] buf=new byte[32768];while(count<maxBytes){job.check();int n=in.read(buf,0,(int)Math.min(buf.length,maxBytes-count));if(n<0)break;count+=n;}}
   catch(IOException e){job.check();if(!deadline.get())throw e;}
   job.check();long elapsed=System.nanoTime()-bodyStart;double speed=mbps(count,elapsed);return new Result(p.id,EngineService.REAL,ping,count,speed,speed<0?"SHORT_SAMPLE":"",System.currentTimeMillis());
  }catch(InterruptedException e){throw e;}catch(Exception e){job.check();return new Result(p.id,EngineService.REAL,ping,count,-1,error(e),System.currentTimeMillis());}
  finally {if(cutoff!=null)cutoff.cancel(false);tasks.hook(job,null);call.cancel();client.connectionPool().evictAll();}
 }
}
