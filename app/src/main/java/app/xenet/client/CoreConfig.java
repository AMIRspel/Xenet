package app.xenet.client;
import org.json.*;
public final class CoreConfig {
 public static String build(Profile p,int httpPort,int socksPort)throws Exception {
  return build(p,httpPort,socksPort,ConnectionOptions.defaults());
 }
 public static String build(Profile p,int httpPort,int socksPort,ConnectionOptions options)throws Exception {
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
  JSONObject sniffing=Parser.obj("enabled",true,"destOverride",Parser.arr("http","tls","quic"),"routeOnly",true);
  JSONObject policy=Parser.obj("levels",Parser.obj("0",Parser.obj("handshake",5,"connIdle",300,"uplinkOnly",1,"downlinkOnly",1,"bufferSize",32)));
  return Parser.obj(
   "log",Parser.obj("loglevel","none"),
   "policy",policy,
   "outbounds",out,
   "inbounds",Parser.arr(
    Parser.obj("tag","http-local","listen","127.0.0.1","port",httpPort,"protocol","http","settings",new JSONObject(),"sniffing",sniffing),
    Parser.obj("tag","socks-local","listen","127.0.0.1","port",socksPort,"protocol","socks","settings",Parser.obj("auth","noauth","udp",true),"sniffing",sniffing)),
   "routing",Parser.obj("domainStrategy","AsIs","rules",Parser.arr(Parser.obj("type","field","inboundTag",Parser.arr("http-local","socks-local"),"outboundTag","proxy")))).toString();
 }
}
