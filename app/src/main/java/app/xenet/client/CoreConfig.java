package app.xenet.client;
import org.json.*;
import java.util.Arrays;
public final class CoreConfig {
 private static final String[] LAN_IPS={"127.0.0.0/8","10.0.0.0/8","172.16.0.0/12","192.168.0.0/16","169.254.0.0/16","224.0.0.0/4","::1/128","fc00::/7","fe80::/10","ff00::/8"};

 public static String build(Profile p,int httpPort,int socksPort)throws Exception {
  return build(p,httpPort,socksPort,ConnectionOptions.defaults(),false,null);
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options)throws Exception {
  return build(p,httpPort,socksPort,options,false,null);
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite)throws Exception {
  return build(p,httpPort,socksPort,options,hasGeosite,null);
 }
 /** Chains Xray (with Ad Blocker, sniffing & HTTP/SOCKS inbounds) onto a local SSH SOCKS5 tunnel. */
 public static String buildForLocalSocks(int sshSocksPort,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite)throws Exception {
  JSONArray outs=Parser.arr(Parser.obj("protocol","socks","tag","proxy","settings",Parser.obj("servers",Parser.arr(Parser.obj("address","127.0.0.1","port",sshSocksPort)))));
  Profile local=new Profile("ssh-local","","SSH","127.0.0.1",sshSocksPort,"socks",outs.toString());
  return buildRuntime(local,httpPort,socksPort,options,hasGeosite,null,true);
 }
 /** Returns true if a legacy TLS config requested allowInsecure=true without pcs/vcn pinning. */
 public static boolean needsCertPin(Profile p){
  if(p==null||"ssh".equals(p.protocol))return false;
  try{
   JSONArray out=new JSONArray(p.outbounds);
   if(out.length()==0)return false;
   JSONObject stream=out.getJSONObject(0).optJSONObject("streamSettings");
   if(stream==null)return false;
   String sec=stream.optString("security","");
   if(!"tls".equalsIgnoreCase(sec)&&!"xtls".equalsIgnoreCase(sec))return false;
   JSONObject tls=stream.optJSONObject("tlsSettings");
   if(tls==null||!tls.optBoolean("allowInsecure",false))return false;
   return tls.optString("pinnedPeerCertSha256","").trim().isEmpty()&&tls.optString("verifyPeerCertByName","").trim().isEmpty();
  }catch(Exception ignored){return false;}
 }
 /** Builds request JSON for Libv2ray.fetchTlsCertSha256 for a legacy allowInsecure profile. */
 public static String certPinTargetJson(Profile p,int timeoutMs){
  if(p==null)return null;
  try{
   JSONArray out=new JSONArray(p.outbounds);
   if(out.length()==0)return null;
   JSONObject primary=out.getJSONObject(0);
   String addr=p.host;int port=p.port;
   JSONObject set=primary.optJSONObject("settings");
   if(set!=null){
    JSONArray arr=set.optJSONArray("vnext");if(arr==null)arr=set.optJSONArray("servers");
    if(arr!=null&&arr.length()>0){
     JSONObject s=arr.getJSONObject(0);
     if(addr==null||addr.isEmpty())addr=s.optString("address","");
     if(port<=0)port=s.optInt("port",443);
    }
   }
   if(addr==null||addr.isEmpty()||port<=0)return null;
   String sni=addr;
   JSONObject stream=primary.optJSONObject("streamSettings");
   if(stream!=null){
    JSONObject tls=stream.optJSONObject("tlsSettings");
    if(tls!=null&&!tls.optString("serverName","").trim().isEmpty())sni=tls.optString("serverName").trim();
   }
   return Parser.obj("address",addr,"port",port,"serverName",sni,"timeoutMs",Math.max(2000,Math.min(timeoutMs,10000))).toString();
  }catch(Exception ignored){return null;}
 }
 /** Normalizes legacy & modern Xray outbounds so both old and new configs run cleanly on Xray-core v26+. */
 static void normalizeOutbounds(JSONArray outbounds,String certSha256)throws Exception {
  for(int i=0;i<outbounds.length();i++){
   JSONObject ob=outbounds.optJSONObject(i);if(ob==null)continue;
   String proto=ob.optString("protocol","");
   JSONObject mux=ob.optJSONObject("mux");
   if(i==0&&mux!=null&&mux.optBoolean("enabled")&&!mux.has("xudpProxyUDP443")
      &&("vless".equals(proto)||"vmess".equals(proto)||"trojan".equals(proto)))mux.put("xudpProxyUDP443","allow");
   JSONObject set=ob.optJSONObject("settings");
   if(set!=null&&("vless".equals(proto)||"vmess".equals(proto))){
    if(i==0&&"vless".equals(proto)&&set.has("address")&&!set.has("vnext")){
     if(set.optString("encryption").trim().isEmpty())set.put("encryption","none");
     if("xtls-rprx-vision".equals(set.optString("flow")))set.put("flow","xtls-rprx-vision-udp443");
    }
    JSONArray vnext=set.optJSONArray("vnext");
    if(vnext!=null){
     for(int j=0;j<vnext.length();j++){
      JSONObject srv=vnext.optJSONObject(j);if(srv==null)continue;
      JSONArray users=srv.optJSONArray("users");
      if(users!=null){
       for(int k=0;k<users.length();k++){
        JSONObject u=users.optJSONObject(k);if(u==null)continue;
        if("vless".equals(proto)){
         if(u.optString("encryption","").trim().isEmpty())u.put("encryption","none");
         if(i==0&&"xtls-rprx-vision".equals(u.optString("flow")))u.put("flow","xtls-rprx-vision-udp443");
         if(u.has("flow")&&u.optString("flow","").trim().isEmpty())u.remove("flow");
        }else if("vmess".equals(proto)){
         if(u.optString("security","").trim().isEmpty())u.put("security","auto");
        }
       }
      }
     }
    }
   }
   JSONObject stream=ob.optJSONObject("streamSettings");
   if(stream==null)continue;
   String net=stream.optString("network","");
   if("splithttp".equalsIgnoreCase(net)){
    stream.put("network","xhttp");
    if(stream.has("splithttpSettings")&&!stream.has("xhttpSettings"))stream.put("xhttpSettings",stream.get("splithttpSettings"));
    stream.remove("splithttpSettings");
   }
   String sec=stream.optString("security","");
   if("xtls".equalsIgnoreCase(sec))stream.put("security","tls");
   JSONObject tls=stream.optJSONObject("tlsSettings");
   if(tls!=null){
    // Xray-core v26.2+ removed allowInsecure and rejects configs containing it.
    tls.remove("allowInsecure");
    if(tls.has("verifyPeerCertInNames")){
     if(tls.optString("verifyPeerCertByName","").trim().isEmpty()){
      JSONArray names=tls.optJSONArray("verifyPeerCertInNames");
      if(names!=null&&names.length()>0){
       StringBuilder sb=new StringBuilder();
       for(int n=0;n<names.length();n++){String nm=names.optString(n,"").trim();if(!nm.isEmpty()){if(sb.length()>0)sb.append(',');sb.append(nm);}}
       if(sb.length()>0)tls.put("verifyPeerCertByName",sb.toString());
      }
     }
     tls.remove("verifyPeerCertInNames");
    }
    for(String emptyKey:new String[]{"pinnedPeerCertSha256","verifyPeerCertByName","echConfigList","fingerprint"}){
     if(tls.has(emptyKey)&&tls.optString(emptyKey,"").trim().isEmpty())tls.remove(emptyKey);
    }
    if(i==0&&certSha256!=null&&!certSha256.trim().isEmpty()&&!tls.has("pinnedPeerCertSha256")){
     tls.put("pinnedPeerCertSha256",certSha256.trim().toLowerCase(java.util.Locale.ROOT));
    }
   }
   JSONObject reality=stream.optJSONObject("realitySettings");
   if(reality!=null){
    reality.remove("allowInsecure");
    if(reality.has("mldsa65Verify")&&reality.optString("mldsa65Verify","").trim().isEmpty())reality.remove("mldsa65Verify");
   }
  }
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite,String certSha256)throws Exception {
  return buildRuntime(p,httpPort,socksPort,options,hasGeosite,certSha256,false);
 }
 private static String buildRuntime(Profile p,int httpPort,int socksPort,ConnectionOptions options,boolean hasGeosite,String certSha256,boolean ssh)throws Exception {
  if(httpPort<1024||httpPort>65535||socksPort<1024||socksPort>65535||httpPort==socksPort)throw new IllegalArgumentException("BAD_PORT");
  JSONArray out=options.apply(new JSONArray(p.outbounds));
  normalizeOutbounds(out,certSha256);
  JSONObject primary=out.getJSONObject(0);
  Parser.allowed(primary.getString("protocol"));
  primary.put("tag","proxy");
  if(ConnectionOptions.tcpCompatible(primary)){
   JSONObject stream=primary.optJSONObject("streamSettings");
   if(stream==null){stream=new JSONObject();primary.put("streamSettings",stream);}
   JSONObject sock=stream.optJSONObject("sockopt");
   if(sock==null){sock=new JSONObject();stream.put("sockopt",sock);}
   if(!sock.has("tcpNoDelay"))sock.put("tcpNoDelay",true);
   if(!sock.has("tcpKeepAliveIdle")&&!sock.has("tcpKeepAliveInterval"))sock.put("tcpKeepAliveIdle",45).put("tcpKeepAliveInterval",15);
   if(options.tcpFastOpen&&!sock.has("tcpFastOpen"))sock.put("tcpFastOpen",true);
  }
  JSONArray rules=new JSONArray();
  String fallbackDns="1.1.1.1".equals(options.dns)?"8.8.8.8":"1.1.1.1";
  if(!ssh){
   out.put(Parser.obj("tag","xenet-dns","protocol","dns","settings",new JSONObject()));
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("xenet-resolver"),"outboundTag","proxy"));
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("socks-local"),"ip",Parser.arr(options.dns,fallbackDns),"network","udp","port","53","outboundTag","xenet-dns"));
  }
  if(ssh){
   // Resolve intercepted DNS via Xray's TCP resolvers over the SSH SOCKS outbound.
   out.put(Parser.obj("tag","ssh-dns","protocol","dns","settings",new JSONObject()));
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("ssh-resolver"),"outboundTag","proxy"));
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("socks-local"),"network","udp","port","53","outboundTag","ssh-dns"));
  }
  boolean needDirect=options.bypassLan||options.bypassIran;
  if(needDirect){
   out.put(Parser.obj("tag","direct","protocol","freedom","settings",Parser.obj("domainStrategy",options.ipv6?"UseIP":"UseIPv4")));
   if(options.bypassLan){
    JSONArray lan=new JSONArray();for(String cidr:LAN_IPS)lan.put(cidr);
    rules.put(Parser.obj("type","field","ip",lan,"outboundTag","direct"));
   }
   if(options.bypassIran){
    JSONArray irDom=new JSONArray();
    if(hasGeosite)irDom.put("geosite:ir");
    irDom.put("domain:ir");
    rules.put(Parser.obj("type","field","domain",irDom,"outboundTag","direct"));
    if(hasGeosite)rules.put(Parser.obj("type","field","ip",Parser.arr("geoip:ir"),"outboundTag","direct"));
   }
  }
  // Keep real-time UDP off multiplexed TCP streams carrying bulk downloads.
  JSONObject mux=primary.optJSONObject("mux");
  if(mux!=null&&mux.optBoolean("enabled")&&"allow".equals(mux.optString("xudpProxyUDP443"))
     &&Arrays.asList("vless","vmess","trojan").contains(primary.optString("protocol"))){
   JSONObject media=new JSONObject(primary.toString());
   media.remove("mux");
   out.put(media.put("tag","xenet-media"));
   // TURN over TCP/TLS and common web traffic get independent connections.
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("http-local","socks-local"),"network","tcp","port","80,443,3478-3481,5349","outboundTag","xenet-media"));
   rules.put(Parser.obj("type","field","inboundTag",Parser.arr("socks-local"),"network","udp","outboundTag","xenet-media"));
  }
  rules.put(Parser.obj("type","field","inboundTag",Parser.arr("http-local","socks-local"),"network","tcp,udp","outboundTag","proxy"));
  JSONObject dnsCfg=Parser.obj("queryStrategy",options.ipv6?"UseIP":"UseIPv4","tag",ssh?"ssh-resolver":"xenet-resolver",
    "servers",Parser.arr("tcp://"+options.dns,"tcp://"+fallbackDns));
  // Some SSH providers disallow direct-tcpip to port 53. Keep the existing
  // resolver order, then retry over HTTPS through the same SSH outbound.
  if(ssh)dnsCfg.getJSONArray("servers").put("https://1.1.1.1/dns-query");
  JSONObject sniffing=Parser.obj("enabled",options.sniffing,"destOverride",Parser.arr("http","tls","quic"),"routeOnly",true);
  JSONObject policy=Parser.obj("levels",Parser.obj("0",Parser.obj("handshake",10,"connIdle",300,"uplinkOnly",10,"downlinkOnly",30,"bufferSize",options.mtu<=1340?64:128)));
  JSONObject config=Parser.obj(
   "log",Parser.obj("loglevel","none"),
   "dns",dnsCfg,
   "policy",policy,
   "outbounds",out,
   "inbounds",Parser.arr(
    Parser.obj("tag","http-local","listen","127.0.0.1","port",httpPort,"protocol","http","settings",new JSONObject(),"sniffing",sniffing),
    Parser.obj("tag","socks-local","listen","127.0.0.1","port",socksPort,"protocol","socks","settings",Parser.obj("auth","noauth","udp",true),"sniffing",sniffing)),
   "routing",Parser.obj("domainStrategy",options.domainStrategy,"domainMatcher","hybrid","rules",rules));
  return config.toString();
 }
}
