package app.xenet.client;
import org.junit.*;import static org.junit.Assert.*;import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.*;import org.json.*;
public class TestPersistenceAndDiagnosticsTest {
 Profile p(String id,String group)throws Exception {return new Profile(id,group,id,"example.com",443,"vless","[{\"protocol\":\"vless\"}]");}
 JSONObject data()throws Exception{return Parser.obj("profiles",new JSONArray(),"groups",new JSONArray(),"selected","","results",new JSONObject());}

 @Test public void realPingRanksByLowestLatencyAfterRealTest()throws Exception {
  Profile speed=p("speed","g"),fastPing=p("fast","g"),slowPing=p("slow","g"),untested=p("untested","g"),failed=p("failed","g");
  Map<String,JSONObject> res=new HashMap<>();
  res.put("speed",Parser.obj("id","speed","kind","real","ping",180,"mbps",12.5,"bytes",2097152,"error",""));
  res.put("fast",Parser.obj("id","fast","kind","ping","ping",90,"mbps",-1,"bytes",0,"error",""));
  res.put("slow",Parser.obj("id","slow","kind","ping","ping",320,"mbps",-1,"bytes",0,"error",""));
  res.put("failed",Parser.obj("id","failed","kind","ping","ping",-1,"mbps",-1,"bytes",0,"error","TIMEOUT"));
  List<Profile> sorted=SpeedRanker.sort(Arrays.asList(failed,untested,slowPing,fastPing,speed),res);
  assertEquals("speed",sorted.get(0).id);
  assertEquals("fast",sorted.get(1).id);
  assertEquals("slow",sorted.get(2).id);
  assertEquals("untested",sorted.get(3).id);
  assertEquals("failed",sorted.get(4).id);
 }

 @Test public void qualityLabelsCoverSpeedAndPing()throws Exception {
  assertEquals("Fast",SpeedRanker.qualityLabel(Parser.obj("mbps",20.0,"ping",120,"error","")));
  assertEquals("Good",SpeedRanker.qualityLabel(Parser.obj("mbps",7.5,"ping",200,"error","")));
  assertEquals("Fair",SpeedRanker.qualityLabel(Parser.obj("mbps",2.0,"ping",300,"error","")));
  assertEquals("Slow",SpeedRanker.qualityLabel(Parser.obj("mbps",0.5,"ping",300,"error","")));
  assertEquals("Fast",SpeedRanker.qualityLabel(Parser.obj("mbps",-1,"ping",110,"error","")));
  assertEquals("Good",SpeedRanker.qualityLabel(Parser.obj("mbps",-1,"ping",280,"error","")));
  assertEquals("Fair",SpeedRanker.qualityLabel(Parser.obj("mbps",-1,"ping",600,"error","")));
  assertEquals("Slow",SpeedRanker.qualityLabel(Parser.obj("mbps",-1,"ping",950,"error","")));
  assertEquals("",SpeedRanker.qualityLabel(Parser.obj("mbps",-1,"ping",-1,"error","TIMEOUT")));
 }

 @Test public void persistedResultsSurviveAndClearOnlyOnUpdatedSubscription()throws Exception {
  JSONObject d=data();
  Store.append(d,Collections.singletonList(p("manual1","")));
  Store.replaceGroup(d,"g1","Sub 1","https://example.test/1",Collections.singletonList(p("sub1","g1")));
  Store.replaceGroup(d,"g2","Sub 2","https://example.test/2",Collections.singletonList(p("sub2","g2")));
  Store.saveResult(d,new Net.Result("manual1","ping",85,0,-1,"",1000L));
  Store.saveResult(d,new Net.Result("sub1","real",140,2097152,18.2,"",2000L));
  Store.saveResult(d,new Net.Result("sub2","ping",210,0,-1,"",3000L));
  Store.validate(d);
  assertEquals(3,Store.resultsMap(d).size());
  // Updating Sub 1 clears Sub 1's cached results even when ID is retained, keeping manual1 and sub2.
  Store.replaceGroup(d,"g1","Sub 1","https://example.test/1",Collections.singletonList(p("sub1-new","g1")));
  Store.validate(d);
  Map<String,JSONObject> after=Store.resultsMap(d);
  assertFalse(after.containsKey("sub1"));
  assertTrue(after.containsKey("manual1"));
  assertTrue(after.containsKey("sub2"));
  assertEquals(85,after.get("manual1").getLong("ping"));
 }

 @Test public void validatePrunesDeletedProfileResults()throws Exception {
  JSONObject d=data();
  Store.append(d,Arrays.asList(p("a",""),p("b","")));
  Store.saveResult(d,new Net.Result("a","ping",50,0,-1,"",1000L));
  Store.saveResult(d,new Net.Result("b","ping",70,0,-1,"",1000L));
  Catalog.deleteProfile(d,"a");
  Store.validate(d);
  Map<String,JSONObject> map=Store.resultsMap(d);
  assertFalse(map.containsKey("a"));
  assertTrue(map.containsKey("b"));
 }

 @Test public void realPingProxyChecksHttpStatus()throws Exception {
  ServerSocket server=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"));
  ExecutorService net=Executors.newCachedThreadPool(),closer=Executors.newCachedThreadPool();
  try {
   net.submit(()->{
    for(int i=0;i<2;i++)try(Socket s=server.accept()){
     s.setSoTimeout(3000);
     BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream()));
     String l;while((l=in.readLine())!=null&&!l.isEmpty()){}
     s.getOutputStream().write("HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes("US-ASCII"));
     s.getOutputStream().flush();
    }catch(Exception ignored){break;}
   });
   Tasks tasks=new Tasks(closer);
   Net.Result ok=Net.pingAt(p("x",""),server.getLocalPort(),2000,tasks,tasks.begin("ping"),"http://sample.invalid/generate_204");
   assertEquals("",ok.error);
   assertTrue(ok.ping>=1);
   assertEquals("ping",ok.kind);
  } finally {
   server.close();net.shutdownNow();closer.shutdownNow();
  }
 }

 @Test public void diagnosticsVerdictsIsolateInternetVsVpn() {
  NetDiagnostics.ProbeResult offline=new NetDiagnostics.ProbeResult(true,false,-1,"Offline","","OFFLINE","");
  NetDiagnostics.ProbeResult directOk=new NetDiagnostics.ProbeResult(true,true,42,"Wi-Fi","https://cp.cloudflare.com/generate_204","","Reachable");
  NetDiagnostics.ProbeResult directFail=new NetDiagnostics.ProbeResult(true,false,-1,"Wi-Fi","","TIMEOUT","");
  NetDiagnostics.ProbeResult vpnOk=new NetDiagnostics.ProbeResult(true,true,155,"VPN","https://www.gstatic.com/generate_204","","Reachable");
  NetDiagnostics.ProbeResult vpnFail=new NetDiagnostics.ProbeResult(true,false,-1,"VPN","","TIMEOUT","");

  assertTrue(NetDiagnostics.diagnose(offline,vpnFail,false,true,false).title.contains("No internet"));
  assertTrue(NetDiagnostics.diagnose(directFail,vpnFail,true,true,false).title.contains("your internet"));
  assertTrue(NetDiagnostics.diagnose(directOk,vpnFail,true,true,false).title.contains("VPN"));
  assertTrue(NetDiagnostics.diagnose(directOk,vpnOk,true,true,false).title.contains("working"));
  assertTrue(NetDiagnostics.diagnose(directFail,vpnOk,true,true,false).title.contains("VPN works"));
 }

 @Test public void speedReportFormatIncludesVpnDownloadUploadAndDirect()throws Exception {
  NetDiagnostics.ProbeResult vpn=new NetDiagnostics.ProbeResult(true,true,145,24.5,9.25,"VPN","https://www.gstatic.com/generate_204","","Reachable");
  NetDiagnostics.ProbeResult direct=new NetDiagnostics.ProbeResult(true,true,38,48.1,16.4,"Wi-Fi","https://cp.cloudflare.com/generate_204","","Reachable");
  NetDiagnostics.Verdict v=NetDiagnostics.diagnose(direct,vpn,true,true,false);
  String report=NetDiagnostics.formatReport("1.2","Germany #1",true,vpn,direct,v,1764940000000L);
  assertTrue(report.contains("Xenet 1.2"));
  assertTrue(report.contains("[With VPN]"));
  assertTrue(report.contains("Server: Germany #1"));
  assertTrue(report.contains("Download: 24.50 Mbps"));
  assertTrue(report.contains("Upload: 9.25 Mbps"));
  assertTrue(report.contains("[Without VPN (Direct)]"));
  assertTrue(report.contains("Download: 48.10 Mbps"));
  assertTrue(report.contains("Upload: 16.40 Mbps"));
  // Round-trip ProbeResult JSON with speeds
  NetDiagnostics.ProbeResult copy=NetDiagnostics.ProbeResult.from(vpn.json());
  assertEquals(24.5,copy.downloadMbps,0.001);
  assertEquals(9.25,copy.uploadMbps,0.001);
 }

 @Test public void coreConfigIncludesPerformancePolicyAndSniffing()throws Exception {
  JSONObject c=new JSONObject(CoreConfig.build(p("id",""),21001,21002));
  assertEquals(128,c.getJSONObject("policy").getJSONObject("levels").getJSONObject("0").getInt("bufferSize"));
  assertTrue(c.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings").getJSONObject("sockopt").getBoolean("tcpNoDelay"));
  assertTrue(c.getJSONArray("inbounds").getJSONObject(0).getJSONObject("sniffing").getBoolean("enabled"));
  assertTrue(c.getJSONArray("inbounds").getJSONObject(1).getJSONObject("sniffing").getBoolean("enabled"));
 }

 @Test public void smartScoreCombinesSpeedAndPing() {
  double fastHighSpeed=Net.smartScore(160,30.0);
  double lowPingSlowSpeed=Net.smartScore(80,1.5);
  assertTrue(fastHighSpeed>lowPingSlowSpeed);
  assertTrue(Net.smartScore(100,10.0)>Net.smartScore(400,10.0));
  assertEquals(-1,Net.smartScore(100,-1),0.001);
  assertEquals(10,NetDiagnostics.computeJitter(Arrays.asList(100L,115L,110L)));
 }

 @Test public void routingAndNetworkOptionsApplyCleanly()throws Exception {
  ConnectionOptions on=new ConnectionOptions(Parser.obj("bypassLan",true,"bypassIran",true,"sniffing",false,"domainStrategy","IPIfNonMatch","ipv6",false,"tcpFastOpen",true,"dns","94.140.14.14","pingUrl","cloudflare"));
  assertTrue(on.bypassLan);
  assertTrue(on.bypassIran);
  assertFalse(on.sniffing);
  assertFalse(on.ipv6);
  assertTrue(on.tcpFastOpen);
  assertEquals("IPIfNonMatch",on.domainStrategy);
  assertEquals("cloudflare",on.pingUrl);
  assertEquals(on.json().toString(),new ConnectionOptions(on.json()).json().toString());
  JSONObject c=new JSONObject(CoreConfig.build(p("id",""),21001,21002,on,true));
  JSONArray outs=c.getJSONArray("outbounds");
  assertEquals("direct",outs.getJSONObject(outs.length()-1).getString("tag"));
  assertTrue(outs.getJSONObject(0).getJSONObject("streamSettings").getJSONObject("sockopt").getBoolean("tcpFastOpen"));
  JSONArray rules=c.getJSONObject("routing").getJSONArray("rules");
  assertEquals("direct",rules.getJSONObject(2).getString("outboundTag"));
  assertEquals("IPIfNonMatch",c.getJSONObject("routing").getString("domainStrategy"));
  assertFalse(c.getJSONArray("inbounds").getJSONObject(0).getJSONObject("sniffing").getBoolean("enabled"));
 }

 @Test public void sshUriAndLocalSocksChainParseCleanly()throws Exception {
  Profile s1=Parser.parse("ssh://alice:secret@1.2.3.4:2222#MySSH","");
  assertEquals("ssh",s1.protocol);
  assertEquals("1.2.3.4",s1.host);
  assertEquals(2222,s1.port);
  assertEquals("MySSH",s1.name);
  JSONObject set=new JSONArray(s1.outbounds).getJSONObject(0).getJSONObject("settings");
  assertEquals("alice",set.getString("user"));
  assertEquals("secret",set.getString("password"));

  Profile s2=Parser.parse("ssh://bob:p%40ss@ssh.example.com","");
  assertEquals(22,s2.port);
  assertEquals("p@ss",new JSONArray(s2.outbounds).getJSONObject(0).getJSONObject("settings").getString("password"));

  JSONObject chained=new JSONObject(CoreConfig.buildForLocalSocks(21000,21001,21002,ConnectionOptions.defaults(),false));
  assertEquals("socks",chained.getJSONArray("outbounds").getJSONObject(0).getString("protocol"));
  assertEquals(21000,chained.getJSONArray("outbounds").getJSONObject(0).getJSONObject("settings").getJSONArray("servers").getJSONObject(0).getInt("port"));
 }

 @Test public void npvtSshShareCodeAndProfileEditWork()throws Exception {
  String b64Host=Base64.getEncoder().encodeToString("ssh.example.test".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  String b64User=Base64.getEncoder().encodeToString("testuser".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  String b64Pass=Base64.getEncoder().encodeToString("testpass".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  String b64Rem=Base64.getEncoder().encodeToString("NPV Server".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  JSONObject npv=Parser.obj("remarks","npvs1:"+b64Rem,"sshHost","npvs1:"+b64Host,"sshPort",2255,"sshUsername","npvs1:"+b64User,"sshPassword","npvs1:"+b64Pass,"udpgwPort",7300);
  String uri="npvt-ssh://"+Base64.getEncoder().encodeToString(npv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  Profile parsed=Parser.parse(uri,"");
  assertEquals("ssh",parsed.protocol);
  assertEquals("NPV Server",parsed.name);
  assertEquals("ssh.example.test",parsed.host);
  assertEquals(2255,parsed.port);
  JSONObject set=new JSONArray(parsed.outbounds).getJSONObject(0).getJSONObject("settings");
  assertEquals("testuser",set.getString("user"));
  assertEquals("testpass",set.getString("password"));
  assertEquals(7300,set.getInt("udpgwPort"));

  // Test in-place Store.updateProfile clears cached test result and preserves selection
  JSONObject d=data();
  Store.append(d,Collections.singletonList(parsed));
  d.put("selected",parsed.id);
  Store.saveResult(d,new Net.Result(parsed.id,"ping",120,0,-1,"",1000L));
  Profile edited=new Profile(parsed.id,"","Edited SSH","ssh2.example.test",2222,"ssh",parsed.outbounds);
  Store.updateProfile(d,edited);
  Store.validate(d);
  assertEquals(parsed.id,d.getString("selected"));
  assertEquals("Edited SSH",Store.profiles(d).get(0).name);
  assertFalse(Store.resultsMap(d).containsKey(parsed.id));
 }

 @Test public void modernVlessXhttpEncryptionAndVcnBuildCleanly()throws Exception {
  String uri="vless://35c82fe9-f49f-4331-8d7f-f4b1068ef8a4@k0911m.v2xenet.site:443?vcn=default.ssl.fastly.net&mode=packet-up&path=%2F8um9iv8unr&security=tls&alpn=h2&encryption=mlkem768x25519plus.native.0rtt.glz9sw6zy71Ypaen0KrqSQxVt1w5uF0NMh5DNonxdWQ&insecure=0&host=aomo9o0y8es2.global.ssl.fastly.net&fp=firefox&type=xhttp&allowInsecure=0&sni=cdn.akamai.steamstatic.com#FastlyXHTTP";
  Profile p=Parser.parse(uri,"");
  assertEquals("vless",p.protocol);
  assertEquals("FastlyXHTTP",p.name);
  assertFalse(CoreConfig.needsCertPin(p));
  JSONObject cfg=new JSONObject(CoreConfig.build(p,21001,21002));
  JSONObject ob=cfg.getJSONArray("outbounds").getJSONObject(0);
  JSONObject user=ob.getJSONObject("settings").getJSONArray("vnext").getJSONObject(0).getJSONArray("users").getJSONObject(0);
  assertEquals("mlkem768x25519plus.native.0rtt.glz9sw6zy71Ypaen0KrqSQxVt1w5uF0NMh5DNonxdWQ",user.getString("encryption"));
  JSONObject stream=ob.getJSONObject("streamSettings");
  assertEquals("xhttp",stream.getString("network"));
  assertEquals("packet-up",stream.getJSONObject("xhttpSettings").getString("mode"));
  assertEquals("/8um9iv8unr",stream.getJSONObject("xhttpSettings").getString("path"));
  assertEquals("aomo9o0y8es2.global.ssl.fastly.net",stream.getJSONObject("xhttpSettings").getString("host"));
  JSONObject tls=stream.getJSONObject("tlsSettings");
  assertEquals("cdn.akamai.steamstatic.com",tls.getString("serverName"));
  assertEquals("default.ssl.fastly.net",tls.getString("verifyPeerCertByName"));
  assertEquals("firefox",tls.getString("fingerprint"));
  assertEquals("h2",tls.getJSONArray("alpn").getString(0));
  assertFalse(tls.has("allowInsecure"));
 }

 @Test public void legacyAllowInsecureAndSplitHttpNormalizeForXray26()throws Exception {
  Profile p=Parser.parse("vless://11111111-1111-4111-8111-111111111111@old.example.test:443?security=tls&type=splithttp&path=%2Fp&allowInsecure=1&sni=sni.example.test#Legacy","");
  assertTrue(CoreConfig.needsCertPin(p));
  JSONObject req=new JSONObject(CoreConfig.certPinTargetJson(p,4000));
  assertEquals("old.example.test",req.getString("address"));
  assertEquals(443,req.getInt("port"));
  assertEquals("sni.example.test",req.getString("serverName"));
  JSONObject cfg=new JSONObject(CoreConfig.build(p,21001,21002,ConnectionOptions.defaults(),false,"deadbeef0123"));
  JSONObject stream=cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
  assertEquals("xhttp",stream.getString("network"));
  JSONObject tls=stream.getJSONObject("tlsSettings");
  assertFalse(tls.has("allowInsecure"));
  assertEquals("deadbeef0123",tls.getString("pinnedPeerCertSha256"));
 }

 @Test public void legacyVerifyPeerCertInNamesMigratesToString()throws Exception {
  JSONObject legacyOut=Parser.obj("protocol","vless","tag","proxy","settings",Parser.obj("vnext",Parser.arr(Parser.obj("address","a.test","port",443,"users",Parser.arr(Parser.obj("id","11111111-1111-4111-8111-111111111111"))))),"streamSettings",Parser.obj("network","splithttp","splithttpSettings",Parser.obj("path","/s"),"security","tls","tlsSettings",Parser.obj("serverName","a.test","allowInsecure",true,"verifyPeerCertInNames",Parser.arr("cdn1.test","cdn2.test"))));
  Profile p=new Profile("id","","LegacyJSON","a.test",443,"vless",Parser.arr(legacyOut).toString());
  JSONObject cfg=new JSONObject(CoreConfig.build(p,21001,21002));
  JSONObject stream=cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
  assertEquals("xhttp",stream.getString("network"));
  assertTrue(stream.has("xhttpSettings"));
  assertFalse(stream.has("splithttpSettings"));
  JSONObject tls=stream.getJSONObject("tlsSettings");
  assertFalse(tls.has("allowInsecure"));
  assertFalse(tls.has("verifyPeerCertInNames"));
  assertEquals("cdn1.test,cdn2.test",tls.getString("verifyPeerCertByName"));
 }

 @Test public void multiLineSubscriptionSkipsUnsupportedLines()throws Exception {
  String sub="# comment\nhysteria2://pass@h.test:443#SkipMe\nvless://11111111-1111-4111-8111-111111111111@ok.test:443?security=tls#KeepMe\ntuic://u:p@t.test:443#SkipMe2";
  List<Profile> rows=Parser.batch(sub,"g1");
  assertEquals(1,rows.size());
  assertEquals("KeepMe",rows.get(0).name);
 }

 @Test public void subAutoUpdateOptionAndDueCheck()throws Exception {
  ConnectionOptions def=ConnectionOptions.defaults();
  assertEquals(8,def.subAutoUpdateHours);
  ConnectionOptions custom=new ConnectionOptions(Parser.obj("subAutoUpdateHours",12));
  assertEquals(12,custom.subAutoUpdateHours);
  ConnectionOptions off=new ConnectionOptions(Parser.obj("subAutoUpdateHours",0));
  assertEquals(0,off.subAutoUpdateHours);
  try{new ConnectionOptions(Parser.obj("subAutoUpdateHours",5));fail();}catch(IllegalArgumentException expected){}
  long now=100_000_000_000L;
  assertFalse(SubAutoUpdater.isDue(0,0,now));
  assertTrue(SubAutoUpdater.isDue(0,8,now));
  assertFalse(SubAutoUpdater.isDue(now-7*3600_000L,8,now));
  assertTrue(SubAutoUpdater.isDue(now-8*3600_000L,8,now));
 }

 @Test public void unencryptedVlessHttpUpgradeBuildsCleanly()throws Exception {
  String uri="vless://35c82fe9-f49f-4331-8d7f-f4b1068ef8a4@wifiyj2f.v2xenet.site:2052?path=%2F&security=&encryption=none&host=irancell-de.v2xenet.site&type=httpupgrade#%F0%9F%87%A9%F0%9F%87%AA%20irancell%2Fwifi%202";
  Profile p=Parser.parse(uri,"");
  assertEquals("vless",p.protocol);
  assertEquals("wifiyj2f.v2xenet.site",p.host);
  assertEquals(2052,p.port);
  assertFalse(CoreConfig.needsCertPin(p));
  JSONObject cfg=new JSONObject(CoreConfig.build(p,21001,21002));
  JSONObject stream=cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings");
  assertEquals("httpupgrade",stream.getString("network"));
  assertEquals("none",stream.getString("security"));
  assertEquals("/",stream.getJSONObject("httpupgradeSettings").getString("path"));
  assertEquals("irancell-de.v2xenet.site",stream.getJSONObject("httpupgradeSettings").getString("host"));
 }

 @Test public void subscriptionUserinfoParsesAndFormatsCleanly()throws Exception {
  SubMeta m=SubMeta.parse("upload=1073741824; download=4294967296; total=10737418240; expire=1900000000");
  assertTrue(m.hasAny());
  assertEquals(0.5f,m.usageRatio(),0.01f);
  long now=1900000000L*1000L-5*86_400_000L;
  assertFalse(m.isExpired(now));
  String summary=m.formatSummary(now);
  assertTrue(summary.contains("5.0 GB / 10.0 GB"));
  assertTrue(summary.contains("5d left"));
  assertTrue(m.isExpired(1900000001L*1000L));
  assertTrue(m.formatSummary(1900000001L*1000L).contains("Expired"));
 }

 @Test public void updateCheckerComparesSemverCorrectly(){
  assertTrue(UpdateChecker.isNewer("v1.2","1.1"));
  assertTrue(UpdateChecker.isNewer("v2.0.0","1.9.9"));
  assertFalse(UpdateChecker.isNewer("v1.1","1.1"));
  assertFalse(UpdateChecker.isNewer("v1.0","1.1"));
 }
}
