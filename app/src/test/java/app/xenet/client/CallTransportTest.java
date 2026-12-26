package app.xenet.client;

import org.junit.Test;
import org.json.*;
import java.io.*;
import static org.junit.Assert.*;

public class CallTransportTest {
 @Test public void androidTunUsesOnlySocksUdp(){
  java.util.List<String> args=TunCommand.build("tun","tun.sock",10081,1400);
  assertTrue(args.contains("--socks5-udp"));
  assertFalse(args.contains("--enable-udprelay"));
  assertEquals("127.0.0.1:10081",args.get(args.indexOf("--socks-server-addr")+1));
 }
 @Test public void visionUsesUdp443WithoutChangingStoredProfile()throws Exception{
  Profile p=Parser.parse("vless://11111111-1111-4111-8111-111111111111@example.org:443?security=tls&flow=xtls-rprx-vision","");
  String runtime=CoreConfig.build(p,12100,12101);
  assertTrue(runtime.contains("xtls-rprx-vision-udp443"));
  assertFalse(p.outbounds.contains("vision-udp443"));
 }
 @Test public void muxPreservesExplicitPolicy()throws Exception{
  JSONObject mux=Parser.obj("enabled",true);
  JSONArray out=Parser.arr(Parser.obj("protocol","vmess","mux",mux));
  CoreConfig.normalizeOutbounds(out,null);
  assertEquals("allow",mux.getString("xudpProxyUDP443"));
  mux.put("xudpProxyUDP443","reject");
  CoreConfig.normalizeOutbounds(out,null);
  assertEquals("reject",mux.getString("xudpProxyUDP443"));
 }
 @Test public void sshDnsUsesTcpEvenWithoutGateway()throws Exception{
  JSONObject config=new JSONObject(CoreConfig.buildForLocalSocks(12345,12100,12101,ConnectionOptions.defaults(),false));
  assertEquals("tcp://1.1.1.1",config.getJSONObject("dns").getJSONArray("servers").getString(0));
  assertEquals("https://1.1.1.1/dns-query",config.getJSONObject("dns").getJSONArray("servers").getString(2));
  assertEquals("ssh-resolver",config.getJSONObject("dns").getString("tag"));
  JSONArray rules=config.getJSONObject("routing").getJSONArray("rules");
  assertEquals("proxy",rules.getJSONObject(0).getString("outboundTag"));
  assertEquals("ssh-dns",rules.getJSONObject(1).getString("outboundTag"));
  Profile p=Parser.parse("ssh://user:pass@example.org:22?udpgwPort=7301&sni=example.org","");
  JSONObject set=new JSONArray(p.outbounds).getJSONObject(0).getJSONObject("settings");
  assertEquals(7301,set.getInt("udpgwPort"));
  assertEquals("example.org",set.getString("sni"));
 }
 @Test public void gatewayFrameRoundTrip()throws Exception{
  UdpGateway gw=new UdpGateway();
  byte[] request={0,0,0,1,1,2,3,4,1,(byte)187,9,10};
  byte[] frame=gw.encode(request,request.length);
  assertArrayEquals(new byte[]{11,0,2,0,0,1,2,3,4,1,(byte)187,9,10},frame);
  assertArrayEquals(request,UdpGateway.read(new DataInputStream(new ByteArrayInputStream(frame))));
  assertEquals(0,gw.encode(request,request.length)[2]);
  request[2]=1;
  assertNull(gw.encode(request,request.length));
  byte[] v6=new byte[23];v6[3]=4;v6[21]=53;
  frame=gw.encode(v6,v6.length);
  assertEquals(10,frame[2]);assertEquals(1,frame[3]);
  assertArrayEquals(v6,UdpGateway.read(new DataInputStream(new ByteArrayInputStream(frame))));
 }
}
