package app.xenet.client;

import android.app.Instrumentation;
import android.os.Bundle;
import go.Seq;
import libv2ray.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.Arrays;
import java.util.UUID;

/** Runs only inside the test APK on an isolated emulator. */
public class TunnelSmoke extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){
  Bundle result=new Bundle();
  try{
   Seq.setContext(getTargetContext());
   Libv2ray.initCoreEnv(getTargetContext().getFilesDir().getAbsolutePath(),"");
   checkTunnel();
   result.putString("result","XENET_UDP_OK");
   finish(-1,result);
  }catch(Throwable failure){
   result.putString("failure",android.util.Log.getStackTraceString(failure));
   finish(0,result);
  }
 }

 private void checkTunnel()throws Exception{
  InetAddress local=InetAddress.getByName("127.0.0.1");
  int http,socks,server;
  try(ServerSocket a=new ServerSocket(0,1,local);ServerSocket b=new ServerSocket(0,1,local);ServerSocket c=new ServerSocket(0,1,local)){
   http=a.getLocalPort();socks=b.getLocalPort();server=c.getLocalPort();
  }
  String id=UUID.randomUUID().toString();
  Profile p=Parser.parse("vless://"+id+"@127.0.0.1:"+server+"?encryption=none","");
  ConnectionOptions options=new ConnectionOptions(Parser.obj("mux","on","bypassLan",false));
  JSONObject cfg=new JSONObject(CoreConfig.build(p,http,socks,options,false));
  cfg.getJSONArray("inbounds").put(Parser.obj("tag","test-server","protocol","vless","listen","127.0.0.1","port",server,
    "settings",Parser.obj("decryption","none","clients",Parser.arr(Parser.obj("id",id)))));
  try(DatagramSocket echo=new DatagramSocket(0,local);DatagramSocket sender=new DatagramSocket(0,local)){
   cfg.getJSONArray("outbounds").put(Parser.obj("tag","echo","protocol","freedom","settings",
     Parser.obj("redirect","127.0.0.1:"+echo.getLocalPort(),"finalRules",Parser.arr(Parser.obj("action","allow","ip",Parser.arr("127.0.0.1"))))));
   // Use distinct echo ports. Rewriting all destinations to one port aliases
   // replies on a shared UDP socket, which is not how a call server behaves.
   for(int peer:new int[]{3478,5349,50033}){
    String tag="echo-"+peer;
    cfg.getJSONArray("outbounds").put(Parser.obj("tag",tag,"protocol","freedom","settings",
     Parser.obj("redirect","127.0.0.1:"+peer,"finalRules",Parser.arr(Parser.obj("action","allow","ip",Parser.arr("127.0.0.1"))))));
    cfg.getJSONObject("routing").getJSONArray("rules").put(Parser.obj("type","field","inboundTag",Parser.arr("test-server"),"port",Integer.toString(peer),"outboundTag",tag));
   }
   cfg.getJSONObject("routing").getJSONArray("rules").put(Parser.obj("type","field","inboundTag",Parser.arr("test-server"),"outboundTag","echo"));
   CoreController core=Libv2ray.newCoreController(new CoreCallbackHandler(){
    public long startup(){return 0;}
    public long shutdown(){return 0;}
    public long onEmitStatus(long level,String message){return 0;}
   });
   core.startLoop(cfg.toString(),0);
   try(Socket control=new Socket(local,socks)){
    control.setSoTimeout(5000);echo.setSoTimeout(5000);sender.setSoTimeout(5000);
    OutputStream out=control.getOutputStream();
    DataInputStream in=new DataInputStream(control.getInputStream());
    out.write(new byte[]{5,1,0});
    if(in.readUnsignedShort()!=0x0500)throw new IOException("SOCKS handshake failed");
    out.write(new byte[]{5,3,0,1,0,0,0,0,0,0});
    byte[] reply=new byte[10];in.readFully(reply);
    if(reply[1]!=0||reply[3]!=1)throw new IOException("UDP association failed");
    int port=(reply[8]&255)*256+(reply[9]&255);
    for(int i=1;i<=32;i++){
     byte[] packet=new byte[10+i*37];packet[3]=1;packet[4]=127;packet[7]=1;
     packet[8]=(byte)(echo.getLocalPort()>>8);packet[9]=(byte)echo.getLocalPort();
     Arrays.fill(packet,10,packet.length,(byte)i);
     sender.send(new DatagramPacket(packet,packet.length,local,port));
     DatagramPacket data=new DatagramPacket(new byte[1500],1500);
     echo.receive(data);echo.send(data);data.setLength(1500);sender.receive(data);
     if(!Arrays.equals(packet,Arrays.copyOf(data.getData(),data.getLength())))throw new IOException("UDP mismatch");
    }
    TunPackets.verify(getTargetContext(),socks,echo);
   }finally{core.stopLoop();}
  }
 }
}
