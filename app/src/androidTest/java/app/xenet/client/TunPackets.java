package app.xenet.client;

import android.content.Context;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Feed IP packets at the native TUN boundary without changing device routes. */
final class TunPackets {
 static InetAddress peerAddress()throws SocketException{
  for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces()))
   for(InetAddress addr:Collections.list(net.getInetAddresses()))
    if(addr instanceof Inet4Address && addr.isSiteLocalAddress() && net.isUp())return addr;
  throw new SocketException("No emulator IPv4");
 }
 private static int peerIp;
 static void verify(Context ctx,int socks,DatagramSocket echo)throws Exception {
  peerIp=ByteBuffer.wrap(peerAddress().getAddress()).getInt();
  String binary=new File(ctx.getApplicationInfo().nativeLibraryDir,"libtun2socks.so").getAbsolutePath();
  File path=new File(ctx.getFilesDir(),"test-tun.sock");
  path.delete();
  List<String> command=TunCommand.build(binary,path.getPath(),socks,1400);
  Process proc=new ProcessBuilder(command).directory(ctx.getFilesDir()).redirectErrorStream(true).start();
  try{
   ParcelFileDescriptor[] ends=ParcelFileDescriptor.createSocketPair();
   try(ParcelFileDescriptor device=ends[0];ParcelFileDescriptor kernel=ends[1]){
    for(int i=0;;i++){
     try(LocalSocket socket=new LocalSocket()){
      socket.connect(new LocalSocketAddress(path.getPath(),LocalSocketAddress.Namespace.FILESYSTEM));
      socket.setFileDescriptorsForSend(new FileDescriptor[]{device.getFileDescriptor()});
      socket.getOutputStream().write(42);break;
     }catch(IOException e){if(i>=40)throw e;Thread.sleep(100);}
    }
    exchange(kernel.getFileDescriptor(),echo);
   }
  }finally{proc.destroy();path.delete();}
  // Start twice on the same descriptor to cover reconnects as well as startup.
  ParcelFileDescriptor[] ends=ParcelFileDescriptor.createSocketPair();
  try(ParcelFileDescriptor device=ends[0];ParcelFileDescriptor kernel=ends[1]){
   for(int pass=0;pass<2;pass++){
    if(!TProxyService.start(ctx.getFilesDir(),device.getFd(),socks,1400,true))throw new IOException("HEV start");
    try{
     Thread.sleep(150);
     if(!TProxyService.running())throw new IOException("HEV exited");
     exchange(kernel.getFileDescriptor(),echo);}catch(IOException e){throw new IOException("HEV pass "+pass+Arrays.toString(TProxyService.TProxyGetStats())+new String(java.nio.file.Files.readAllBytes(new File(ctx.getFilesDir(),"test-hev.log").toPath())),e);}
    finally{TProxyService.stop();}
   }
  }
 }

 private static void exchange(FileDescriptor fd,DatagramSocket echo)throws Exception{
    for(int port:new int[]{3478,443,5349,50033}){
     try(DatagramSocket local=port==443?null:new DatagramSocket(port,peerAddress())){
     DatagramSocket peer=local==null?echo:local;
     peer.setSoTimeout(5000);
     for(int size:new int[]{20,161,1200,1372}){
      byte[] payload=new byte[size];
      Arrays.fill(payload,(byte)port);
      byte[] packet=ipv4(port,payload);
      if(Os.write(fd,packet,0,packet.length)!=packet.length)throw new IOException("Short TUN write");
      DatagramPacket data=new DatagramPacket(new byte[1500],1500);
      try{peer.receive(data);}catch(SocketTimeoutException e){throw new IOException("TUN upload timeout "+port+"/"+size,e);}
      if(!Arrays.equals(payload,Arrays.copyOf(data.getData(),data.getLength())))throw new IOException("TUN upload mismatch");
      peer.send(data);
      StructPollfd poll=new StructPollfd();poll.fd=fd;poll.events=(short)OsConstants.POLLIN;
      if(Os.poll(new StructPollfd[]{poll},5000)!=1)throw new IOException("No return packet");
      byte[] reply=new byte[1500];
      int n=Os.read(fd,reply,0,reply.length);
      ByteBuffer header=ByteBuffer.wrap(reply);
      if(n!=packet.length||header.getInt(12)!=destination(port)||header.getInt(16)!=0xac130002
        ||(header.getShort(20)&65535)!=port||header.getShort(22)!=sourcePort(port)
        ||!Arrays.equals(payload,Arrays.copyOfRange(reply,28,n)))throw new IOException("TUN download mismatch "+port+"/"+size+" returned "+(header.getShort(20)&65535)+" bytes "+n);
     }
     }
    }
 }

 // Only port 443 requires a redirected echo port on an unprivileged emulator.
 // Keep the remaining three destinations on the same socket, without a redirect.
 private static short sourcePort(int port){return (short)(port==443?24002:24001);}
 private static int destination(int port){return port==443?0xc0000201:peerIp;}
 private static byte[] ipv4(int port,byte[] payload){
  int len=payload.length+8;
  ByteBuffer b=ByteBuffer.allocate(20+len);
  b.putShort((short)0x4500).putShort((short)b.capacity()).putInt(0).putShort((short)0x4011).putShort((short)0);
  b.putInt(0xac130002).putInt(destination(port));
  b.putShort(sourcePort(port)).putShort((short)port).putShort((short)len).putShort((short)0).put(payload);
  b.putShort(10,checksum(b.array(),0,20,0));
  b.putShort(26,checksum(b.array(),12,b.capacity(),17+len));
  return b.array();
 }
 private static short checksum(byte[] bytes,int start,int end,int sum){
  for(int i=start;i<end;i++)sum+=(bytes[i]&255)<<((i%2==0)?8:0);
  while(sum>65535)sum=(sum&65535)+(sum>>>16);
  return (short)(sum==65535?65535:~sum);
 }
}
