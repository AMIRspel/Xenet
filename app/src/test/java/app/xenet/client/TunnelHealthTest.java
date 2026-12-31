package app.xenet.client;

import org.junit.Test;
import java.util.concurrent.*;
import org.json.*;
import static org.junit.Assert.*;

public class TunnelHealthTest {
 @Test public void handoffDiscardsOldFailuresAndProbesImmediately()throws Exception{
  TunnelHealth h=new TunnelHealth();
  h.reset(0);
  assertFalse(h.sample(false));
  assertFalse(h.sample(false));
  // Capture the probe without opening a socket.
  ThreadPoolExecutor pool=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new LinkedBlockingQueue<>()){
   @Override public void execute(Runnable task){getQueue().add(task);}
  };
  try{
   assertFalse(h.check(2000,pool,0,""));
   assertTrue(pool.getQueue().isEmpty());
   h.networkChanged(2000);
   assertFalse(h.sample(false));
   assertFalse(h.check(2000,pool,0,""));
   assertEquals(1,pool.getQueue().size());
  }finally{pool.shutdownNow();}
 }
 @Test public void stableRecoveryWithoutRestartLoops(){
  TunnelHealth h=new TunnelHealth();
  assertFalse(h.sample(false));
  assertFalse(h.sample(false));
  assertFalse(h.sample(true));
  for(int outage=0;outage<2;outage++){
   assertFalse(h.sample(false));
   assertFalse(h.sample(false));
   assertTrue(h.sample(false));
   h.reset(0);
   for(int i=0;i<6;i++)assertFalse(h.sample(false));
   assertFalse(h.sample(true));
  }
 }
 @Test public void separateMediaOnMuxAndConstrainedBuffer()throws Exception{
  Profile p=Parser.parse("vless://c23f5e1e-5a32-4bbb-ac0a-b35320147766@127.0.0.1:23321?encryption=none","");
  ConnectionOptions options=new ConnectionOptions(Parser.obj("mux","on","mtu",1280));
  JSONObject c=new JSONObject(CoreConfig.build(p,23001,23002,options,false));
  JSONArray outs=c.getJSONArray("outbounds");
  JSONObject media=outs.getJSONObject(outs.length()-1);
  assertEquals("xenet-media",media.getString("tag"));
  assertFalse(media.has("mux"));
  assertTrue(outs.getJSONObject(0).getJSONObject("mux").getBoolean("enabled"));
  JSONArray rules=c.getJSONObject("routing").getJSONArray("rules");
  assertEquals("udp",rules.getJSONObject(rules.length()-2).getString("network"));
  assertEquals("xenet-dns",rules.getJSONObject(1).getString("outboundTag"));
  assertEquals(2,c.getJSONObject("dns").getJSONArray("servers").length());
  assertEquals(64,c.getJSONObject("policy").getJSONObject("levels").getJSONObject("0").getInt("bufferSize"));
  assertFalse(p.outbounds.contains("xenet-media"));
 }
}
