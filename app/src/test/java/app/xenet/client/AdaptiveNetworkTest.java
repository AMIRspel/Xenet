package app.xenet.client;

import org.junit.Test;
import static org.junit.Assert.*;
import java.net.*;
import java.io.*;
import java.util.concurrent.*;

public class AdaptiveNetworkTest {
 @Test public void removeHistoryOnce()throws Exception{
  org.json.JSONObject data=new org.json.JSONObject("{history:[],historyEpoch:1,options:{disableLearning:false,sharedHistory:true,dns:1},results:{p:42}}");
  assertTrue(Store.removeLearning(data));assertFalse(Store.removeLearning(data));
  assertEquals(2,data.length());assertEquals(1,data.getJSONObject("options").length());
  assertEquals(42,data.getJSONObject("results").getInt("p"));
 }
 @Test public void mtuBoundsAndManualOverride()throws Exception{
  assertEquals(1280,AdaptiveMtu.choose(1280,false));
  assertEquals(1400,AdaptiveMtu.choose(9000,true));
  assertEquals(1380,AdaptiveMtu.choose(1500,true));
  assertEquals(1360,AdaptiveMtu.choose(0,false));
  assertTrue(ConnectionOptions.defaults().autoMtu);
  assertFalse(new ConnectionOptions(ConnectionOptions.merge(null,Parser.obj("mtu",1400))).autoMtu);
  assertFalse(new ConnectionOptions(Parser.obj("mtu",1360)).autoMtu);
 }
 @Test public void stabilityBeatsFastFlakyServer(){
  assertArrayEquals(new int[]{10,20},ServerQuality.summarize(new long[]{10,20,-1,30,40}));
  assertArrayEquals(new int[]{-1,100},ServerQuality.summarize(new long[]{-1,-1}));
  assertTrue(ServerQuality.score(110,10,5,0)>ServerQuality.score(80,30,35,20));
 }
 @Test public void socksProbeIgnoresMismatchedReplies()throws Exception{
  InetAddress local=InetAddress.getByName("127.0.0.1");
  try(ServerSocket tcp=new ServerSocket(0,1,local);DatagramSocket udp=new DatagramSocket(0,local)){
   tcp.setSoTimeout(2500);udp.setSoTimeout(2500);
   FutureTask<Void> relay=new FutureTask<>(()->{
    try(Socket c=tcp.accept()){
     DataInputStream in=new DataInputStream(c.getInputStream());
     DataOutputStream out=new DataOutputStream(c.getOutputStream());
     in.readFully(new byte[3]);out.writeShort(0x0500);
     in.readFully(new byte[10]);out.writeInt(0x05000001);out.writeInt(0x7f000001);out.writeShort(udp.getLocalPort());
     for(int i=0;i<5;i++){
      DatagramPacket q=new DatagramPacket(new byte[128],128);udp.receive(q);
      assertEquals(53,q.getData()[9]);q.getData()[12]|=128;
      if(i==2)q.getData()[11]++;
      udp.send(q);
     }
    }
    return null;
   });
   new Thread(relay).start();
   Net.Result r=new Net.Result("id",25,100,10,"");
   ServerQuality.probe(r,tcp.getLocalPort(),"1.1.1.1",new Tasks.Job("smart"));
   relay.get(4,TimeUnit.SECONDS);assertEquals(20,r.loss);assertTrue(r.jitter>=0);
  }
 }
}
