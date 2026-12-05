package app.xenet.client;
import org.json.*;
public final class CoreConfig {
 private static final String[] AD_DOMAINS={
  "domain:doubleclick.net","domain:googlesyndication.com","domain:googleadservices.com","domain:adservice.google.com",
  "domain:ads.youtube.com","domain:ads-fa.spotify.com","domain:adeventtracker.spotify.com",
  "domain:unityads.unity3d.com","domain:applovin.com","domain:vungle.com","domain:ironsrc.com","domain:adcolony.com","domain:chartboost.com",
  "domain:taboola.com","domain:outbrain.com","domain:criteo.com","domain:adnxs.com","domain:pubmatic.com","domain:rubiconproject.com",
  "domain:openx.net","domain:adsrvr.org","domain:scorecardresearch.com","domain:appsflyer.com","domain:adjust.com","domain:app-measurement.com",
  "domain:yektanet.com","domain:tapsell.ir","domain:adivery.com","domain:sanjagh.pro","domain:sabavision.com","domain:kaprila.com","domain:mediaad.org"
 };
 public static String build(Profile p,int httpPort,int socksPort)throws Exception {
  return build(p,httpPort,socksPort,ConnectionOptions.defaults(),false);
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options)throws Exception {
  return build(p,httpPort,socksPort,options,false);
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite)throws Exception {
  if(httpPort<1024||httpPort>65535||socksPort<1024||socksPort>65535||httpPort==socksPort)throw new IllegalArgumentException("BAD_PORT");
  JSONArray out=options.apply(new JSONArray(p.outbounds));
  JSONObject primary=out.getJSONObject(0);
  Parser.allowed(primary.getString("protocol"));
  primary.put("tag","proxy");
  if(ConnectionOptions.tcpCompatible(primary)){
   JSONObject stream=primary.optJSONObject("streamSettings");
   if(stream==null){stream=new JSONObject();primary.put("streamSettings",stream);}
   JSONObject sock=stream.optJSONObject("sockopt");
   if(sock==null){sock=new JSONObject();stream.put("sockopt",sock);}
   if(!sock.has("tcpNoDelay"))sock.put("tcpNoDelay",true);
  }
  JSONArray rules=new JSONArray();
  if(options.adBlock){
   out.put(Parser.obj("tag","block","protocol","blackhole","settings",new JSONObject()));
   JSONArray blocked=new JSONArray();
   if(hasGeosite)blocked.put("geosite:category-ads-all");
   for(String d:AD_DOMAINS)blocked.put(d);
   rules.put(Parser.obj("type","field","domain",blocked,"outboundTag","block"));
  }
  rules.put(Parser.obj("type","field","inboundTag",Parser.arr("http-local","socks-local"),"outboundTag","proxy"));
  JSONObject sniffing=Parser.obj("enabled",true,"destOverride",Parser.arr("http","tls","quic"),"routeOnly",true);
  JSONObject policy=Parser.obj("levels",Parser.obj("0",Parser.obj("handshake",5,"connIdle",300,"uplinkOnly",1,"downlinkOnly",1,"bufferSize",32)));
  return Parser.obj(
   "log",Parser.obj("loglevel","none"),
   "policy",policy,
   "outbounds",out,
   "inbounds",Parser.arr(
    Parser.obj("tag","http-local","listen","127.0.0.1","port",httpPort,"protocol","http","settings",new JSONObject(),"sniffing",sniffing),
    Parser.obj("tag","socks-local","listen","127.0.0.1","port",socksPort,"protocol","socks","settings",Parser.obj("auth","noauth","udp",true),"sniffing",sniffing)),
   "routing",Parser.obj("domainStrategy","AsIs","rules",rules)).toString();
 }
}
