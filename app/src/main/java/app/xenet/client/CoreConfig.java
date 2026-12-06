package app.xenet.client;
import org.json.*;
public final class CoreConfig {
 private static final String[] AD_RULES={
  // Global web & mobile ad networks
  "domain:doubleclick.net","domain:googlesyndication.com","domain:googleadservices.com","domain:adservice.google.com",
  "domain:pagead2.googlesyndication.com","domain:tpc.googlesyndication.com","domain:ads.youtube.com","domain:ad.doubleclick.net",
  "domain:pubads.g.doubleclick.net","domain:securepubads.g.doubleclick.net","domain:ads.google.com","domain:admob.com",
  "domain:ads-fa.spotify.com","domain:adeventtracker.spotify.com","domain:audio-ads.spotify.com","domain:heads-fa.spotify.com",
  "domain:amazon-adsystem.com","domain:aax.amazon-adsystem.com","domain:an.facebook.com","domain:ads.facebook.com",
  "domain:ads.instagram.com","domain:ads.tiktok.com","domain:analytics.tiktok.com","domain:ads.twitter.com","domain:ads-api.twitter.com",
  "domain:ads.reddit.com","domain:events.reddit.com","domain:ads.pinterest.com","domain:ads.linkedin.com","domain:ads.snapchat.com",
  "domain:bat.bing.com","domain:ads.yahoo.com","domain:an.yandex.ru","domain:mc.yandex.ru",
  // Mobile ad SDKs
  "domain:unityads.unity3d.com","domain:applovin.com","domain:applvn.com","domain:vungle.com","domain:ironsrc.com",
  "domain:adcolony.com","domain:chartboost.com","domain:mopub.com","domain:mintegral.com","domain:pangle-global.com",
  "domain:startappservice.com","domain:inmobi.com","domain:tapjoy.com","domain:flurry.com","domain:smaato.net",
  // Programmatic, native & popup/redirect ad networks
  "domain:taboola.com","domain:outbrain.com","domain:mgid.com","domain:revcontent.com","domain:criteo.com","domain:adnxs.com",
  "domain:pubmatic.com","domain:rubiconproject.com","domain:openx.net","domain:adsrvr.org","domain:media.net","domain:sharethrough.com",
  "domain:triplelift.com","domain:casalemedia.com","domain:popads.net","domain:popcash.net","domain:propellerads.com",
  "domain:adsterra.com","domain:exoclick.com","domain:juicyads.com","domain:trafficjunky.net","domain:clickadu.com",
  "domain:monetag.com","domain:richads.com","domain:galaksion.com","domain:evadav.com","domain:pushground.com","domain:hilltopads.net",
  // Trackers & analytics
  "domain:google-analytics.com","domain:googletagmanager.com","domain:app-measurement.com","domain:appsflyer.com",
  "domain:adjust.com","domain:branch.io","domain:kochava.com","domain:singular.net","domain:amplitude.com","domain:mixpanel.com",
  "domain:hotjar.com","domain:clarity.ms","domain:scorecardresearch.com","domain:quantserve.com","domain:comscore.com",
  "domain:imrworldwide.com","domain:demdex.net","domain:omtrdc.net","domain:bluekai.com","domain:krxd.net",
  // Iranian web & mobile ad networks
  "domain:yektanet.com","domain:tapsell.ir","domain:adivery.com","domain:sanjagh.pro","domain:sabavision.com",
  "domain:kaprila.com","domain:mediaad.org","domain:najva.com","domain:pushe.co","domain:chabok.io",
  "domain:magnetadservices.com","domain:adad.ir","domain:deema.agency","domain:anetwork.ir","domain:clickyab.com",
  "domain:adnegah.net","domain:faradid.ir","domain:adtrace.io","domain:metrix.ir",
  // High-confidence ad keywords
  "keyword:adservice.","keyword:doubleclick","keyword:googlesyndication","keyword:adsystem.","keyword:adserver.","keyword:pagead"
 };

 public static String build(Profile p,int httpPort,int socksPort)throws Exception {
  return build(p,httpPort,socksPort,ConnectionOptions.defaults(),false);
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options)throws Exception {
  return build(p,httpPort,socksPort,options,false);
 }
 /** Chains Xray (with Ad Blocker, sniffing & HTTP/SOCKS inbounds) onto a local SSH SOCKS5 tunnel. */
 public static String buildForLocalSocks(int sshSocksPort,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite)throws Exception {
  JSONArray outs=Parser.arr(Parser.obj("protocol","socks","tag","proxy","settings",Parser.obj("servers",Parser.arr(Parser.obj("address","127.0.0.1","port",sshSocksPort)))));
  Profile local=new Profile("ssh-local","","SSH","127.0.0.1",sshSocksPort,"socks",outs.toString());
  return build(local,httpPort,socksPort,options,hasGeosite);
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
   out.put(Parser.obj("tag","block","protocol","blackhole","settings",Parser.obj("response",Parser.obj("type","http"))));
   JSONArray blocked=new JSONArray();
   if(hasGeosite)blocked.put("geosite:category-ads-all");
   for(String d:AD_RULES)blocked.put(d);
   rules.put(Parser.obj("type","field","domain",blocked,"outboundTag","block"));
  }
  rules.put(Parser.obj("type","field","inboundTag",Parser.arr("http-local","socks-local"),"outboundTag","proxy"));
  JSONObject sniffing=Parser.obj("enabled",true,"destOverride",Parser.arr("http","tls","quic"),"routeOnly",true);
  JSONObject policy=Parser.obj("levels",Parser.obj("0",Parser.obj("handshake",5,"connIdle",300,"uplinkOnly",1,"downlinkOnly",1,"bufferSize",32)));
  JSONObject config=Parser.obj(
   "log",Parser.obj("loglevel","none"),
   "policy",policy,
   "outbounds",out,
   "inbounds",Parser.arr(
    Parser.obj("tag","http-local","listen","127.0.0.1","port",httpPort,"protocol","http","settings",new JSONObject(),"sniffing",sniffing),
    Parser.obj("tag","socks-local","listen","127.0.0.1","port",socksPort,"protocol","socks","settings",Parser.obj("auth","noauth","udp",true),"sniffing",sniffing)),
   "routing",Parser.obj("domainStrategy",options.adBlock?"IPIfNonMatch":"AsIs","rules",rules));
  if(options.adBlock){
   config.put("dns",Parser.obj("servers",Parser.arr("94.140.14.14","94.140.15.15")));
  }
  return config.toString();
 }
}
