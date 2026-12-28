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
  long loaded;
  int jitter=-1,loss=-1;
  public final String id,kind,error;public final long ping,bytes,testedAt;public final double mbps;
  Result(String id,long ping,long bytes,double mbps,String error){this(id,"",ping,bytes,mbps,error,System.currentTimeMillis());}
  Result(String id,String kind,long ping,long bytes,double mbps,String error,long testedAt){this.id=id;this.kind=kind==null?"":kind;this.ping=ping;this.bytes=bytes;this.mbps=mbps;this.error=error==null?"":error;this.testedAt=testedAt;}
  public JSONObject json()throws Exception{return Parser.obj("id",id,"kind",kind,"ping",ping,"loaded",loaded,"mbps",mbps,"bytes",bytes,"error",error,"testedAt",testedAt,"jitter",jitter,"loss",loss);}
  public static Result from(JSONObject o){Result parsed=new Result(o.optString("id"),o.optString("kind"),o.optLong("ping",-1),o.optLong("bytes",0),o.optDouble("mbps",-1),o.optString("error"),o.optLong("testedAt",0));parsed.loaded=o.optLong("loaded",0);return parsed;}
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
  Result probe=pingThroughProxy(p,httpPort,Math.max(pingTimeoutMs,4000),pingUrl,tasks,job);
  return downloadThroughProxy(p,httpPort,tasks,job,timer,probe,downloadUrl(BYTES),RANGE_DOWNLOAD_URL,BYTES,BODY_MS);
 }
 private static String downloadUrl(int limit){
  return "https://speed.cloudflare.com/__down?bytes="+limit+"&xenet="+System.nanoTime();
 }

 static SmartSelector.Sample smartProbe(Profile p,int port,int timeout,String key,Tasks tasks,Tasks.Job job,
    ScheduledExecutorService timer,boolean full,boolean speed,Semaphore transfers)throws Exception {
  String primary=resolvePingUrl(key);
  String alternate=primary.equals(PING_URL_FALLBACK)?PING_URL_PRIMARY:PING_URL_FALLBACK;
  return smartEndpoints(p,port,timeout,tasks,job,timer,full,speed,transfers,primary,alternate,downloadUrl(!full?131072:sampleLimit(speed)),RANGE_DOWNLOAD_URL);
 }
 private static int sampleLimit(boolean speed){return speed?1536*1024:512*1024;}

 // Host tests supply local HTTP fixtures through the same loopback proxy transport.
 static SmartSelector.Sample smartEndpoints(Profile p,int port,int timeout,Tasks tasks,Tasks.Job job,
    ScheduledExecutorService timer,boolean full,boolean speed,Semaphore transfers,
    String primary,String alternate,String url1,String url2)throws Exception {
  Result idle=pingAt(p,port,timeout,tasks,job,primary);
  if(!idle.error.isEmpty()){
   primary=alternate;
   idle=pingAt(p,port,timeout,tasks,job,primary);
  }
  SmartSelector.Sample sample=new SmartSelector.Sample(p,idle);
  if(!full){
   if(!speed&&idle.ping>0)return sample;
   transfers.acquire();
   try{
    for(String url:new String[]{url1,url2}){
     Result hint=measureBounded(p,port,tasks,job,timer,url,131072,350);
     if(hint.mbps<=0)continue;
     sample.result=new Result(p.id,EngineService.PING,idle.ping>0?idle.ping:hint.ping,hint.bytes,hint.mbps,"",System.currentTimeMillis());
     break;
    }
   }finally{transfers.release();}
   return sample;
  }
  int limit=sampleLimit(speed);
  long duration=speed?2000:1100;
  LoadedProbe loaded=idle.ping>0?new LoadedProbe(port,primary):null;
  Result body=null;
  for(String url:new String[]{url1,url2}){
   body=measureBounded(p,port,tasks,job,timer,url,limit,duration,loaded);
   if(body.error.isEmpty())break;
  }
  job.check();
  if(body.mbps>0){
   sample.result=new Result(p.id,EngineService.REAL,idle.ping>0?idle.ping:body.ping,body.bytes,body.mbps,"",System.currentTimeMillis());
   sample.loaded=loaded==null?0:loaded.latency;
  }else if(idle.ping>0)sample.result=new Result(p.id,EngineService.REAL,idle.ping,0,-1,"",System.currentTimeMillis());
  return sample;
 }

 // Use an independent connection so the latency request cannot queue behind the body on HTTP/1.1.
 private static final class LoadedProbe {
  final OkHttpClient client;
  final Request request;
  volatile long latency=-1;
  Call call;
  LoadedProbe(int port,String endpoint){
   client=CLIENT.newBuilder().connectionPool(new ConnectionPool())
    .proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",port)))
    .callTimeout(2,TimeUnit.SECONDS).build();
   request=new Request.Builder().url(endpoint).header("Cache-Control","no-store").build();
  }
  void start(){
   latency=-1;
   call=client.newCall(request);
   long start=System.nanoTime();
   call.enqueue(new Callback(){
    public void onFailure(Call c,IOException ignored){}
    public void onResponse(Call c,Response r){
     try(Response response=r){
      if(response.code()==204||response.code()==200&&response.body()!=null&&response.body().source().exhausted())
       latency=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
     }catch(IOException ignored){}
    }
   });
  }
  void stop(){if(call!=null)call.cancel();client.connectionPool().evictAll();}
 }
 static boolean verifyTunnel(Profile p,int port,String key,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer)throws Exception {
  String a=resolvePingUrl(key);
  String b=a.equals(PING_URL_FALLBACK)?PING_URL_PRIMARY:PING_URL_FALLBACK;
  return verifyEndpoints(p,port,tasks,job,timer,new String[]{a,b},
   new String[]{downloadUrl(32768),RANGE_DOWNLOAD_URL});
 }
 static boolean verifyEndpoints(Profile p,int port,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,
    String[] latencyUrls,String[] downloads)throws Exception{
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
  for(String url:latencyUrls){
   if(System.nanoTime()>=deadline)break;
   if(pingAt(p,port,2000,tasks,job,url).ping>0)return true;
  }
  for(String url:downloads){
   if(System.nanoTime()>=deadline)break;
   if(measureBounded(p,port,tasks,job,timer,url,32768,1000).mbps>0)return true;
  }
  return false;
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
  return measureBounded(p,httpPort,tasks,job,timer,endpoint,maxBytes,maxMs,null);
 }
 private static Result measureBounded(Profile p,int httpPort,Tasks tasks,Tasks.Job job,ScheduledExecutorService timer,String endpoint,int maxBytes,long maxMs,LoadedProbe loaded)throws Exception {
  job.check();
  OkHttpClient client=CLIENT.newBuilder()
   .connectionPool(new ConnectionPool())
   .callTimeout(maxMs==350?1800:maxMs+4000,TimeUnit.MILLISECONDS)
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
   bodyStart=System.nanoTime();
   if(loaded!=null)loaded.start();
   cutoff=timer.schedule(()->{deadline.set(true);call.cancel();},maxMs,TimeUnit.MILLISECONDS);
   try(InputStream in=r.body().byteStream()){byte[] buf=new byte[32768];while(count<maxBytes){job.check();int n=in.read(buf,0,(int)Math.min(buf.length,maxBytes-count));if(n<0)break;count+=n;}}
   catch(IOException e){job.check();if(!deadline.get())throw e;}
   job.check();long elapsed=System.nanoTime()-bodyStart;double speed=mbps(count,elapsed);return new Result(p.id,EngineService.REAL,ping,count,speed,speed<0?"SHORT_SAMPLE":"",System.currentTimeMillis());
  }catch(InterruptedException e){throw e;}catch(Exception e){job.check();return new Result(p.id,EngineService.REAL,ping,count,-1,error(e),System.currentTimeMillis());}
  finally {if(loaded!=null)loaded.stop();if(cutoff!=null)cutoff.cancel(false);tasks.hook(job,null);call.cancel();client.connectionPool().evictAll();}
 }
}
