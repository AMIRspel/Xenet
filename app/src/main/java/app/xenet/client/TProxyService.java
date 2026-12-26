package app.xenet.client;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** HEV JNI entry points. The engine owns the TUN descriptor across reconnects. */
final class TProxyService {
 private static native boolean TProxyStartService(String path,int fd);
 private static native boolean TProxyStopService();
 private static native boolean TProxyIsRunning();
 static native long[] TProxyGetStats();
 private static boolean loaded;

 static String config(int socks,int mtu,boolean ipv6){
  if(socks<1||socks>65535||mtu<1280||mtu>1500)throw new IllegalArgumentException("BAD_TUN_OPTIONS");
  return "tunnel:\n  mtu: "+mtu+"\n  ipv4: 172.19.0.2\n"+
    (ipv6?"  ipv6: 'fdfe:dcba:9876::2'\n":"")+
    "socks5:\n  address: 127.0.0.1\n  port: "+socks+"\n  udp: 'udp'\n"+
    "misc:\n  tcp-read-write-timeout: 300000\n  udp-read-write-timeout: 60000\n  log-level: error\n";
 }

 static boolean start(File dir,int fd,int socks,int mtu,boolean ipv6)throws IOException{
  if(!loaded){
   System.loadLibrary("hev-socks5-tunnel");
   loaded=true;
  }
  File file=new File(dir,"xenet-tun.yml");
  try(FileOutputStream stream=new FileOutputStream(file)){
   stream.write(config(socks,mtu,ipv6).replace("log-level: error","log-level: debug\n  log-file: "+new File(dir,"test-hev.log")).getBytes(StandardCharsets.UTF_8));
  }
  return TProxyStartService(file.getAbsolutePath(),fd);
 }
 static boolean running(){return loaded&&TProxyIsRunning();}
 static void stop(){if(loaded)TProxyStopService();}
}
