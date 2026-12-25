package app.xenet.client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** SOCKS5 UDP association over one SSH channel to a BadVPN UDP gateway. */
final class UdpGateway {
 private final Map<InetSocketAddress,Integer> routes=new LinkedHashMap<>(16,0.75f,true);

 byte[] encode(byte[] packet,int len)throws IOException{
  return encode(packet,len,null);
 }
 private byte[] encode(byte[] packet,int len,byte[] storage)throws IOException{
  if(len<4||len>packet.length||len-1>65507||packet[0]!=0||packet[1]!=0||packet[2]!=0)return null;
  int flags=0,header=10;
  if(packet[3]==4){flags=8;header=22;}
  else if(packet[3]!=1)return null; // No local DNS for domain-form addresses.
  if(len<=header)return null;
  InetAddress ip=InetAddress.getByAddress(Arrays.copyOfRange(packet,4,header-2));
  InetSocketAddress dest=new InetSocketAddress(ip,((packet[header-2]&255)<<8)|(packet[header-1]&255));
  Integer id=routes.get(dest);
  if(id==null){
   if(routes.size()>=256){
    Iterator<Integer> oldest=routes.values().iterator();
    id=oldest.next();oldest.remove();
   }else id=routes.size();
   routes.put(dest,id);flags|=2;
  }
  // PacketProto lengths and connection IDs are little-endian. Ports stay in network order.
  byte[] frame=storage==null?new byte[len+1]:storage;
  System.arraycopy(packet,4,frame,5,len-4);
  frame[0]=(byte)(len-1);frame[1]=(byte)((len-1)>>8);
  frame[2]=(byte)flags;frame[3]=id.byteValue();frame[4]=(byte)(id>>8);
  return frame;
 }

 static byte[] read(DataInputStream in)throws IOException{
  return read(in,null);
 }
 private static byte[] read(DataInputStream in,DatagramPacket target)throws IOException{
  int n=in.readUnsignedByte()|(in.readUnsignedByte()<<8);
  if(n<3||n>65507)throw new IOException("BAD_UDPGW_FRAME");
  byte[] packet=target!=null&&target.getData().length>=n+1?target.getData():new byte[n+1];
  if(target!=null)target.setData(packet,0,n+1);
  in.readFully(packet,1,n);
  if((packet[1]&1)!=0)return null;
  boolean v6=(packet[1]&8)!=0;
  if(n+1<=(v6?22:10))throw new IOException("BAD_UDPGW_FRAME");
  packet[1]=0;packet[2]=0;packet[3]=(byte)(v6?4:1);
  return packet;
 }

 void serve(Socket control,InputStream channelIn,OutputStream channelOut,ExecutorService pool,Runnable stop,Runnable prioritize)throws IOException{
  try(DatagramSocket udp=new DatagramSocket(0,InetAddress.getByName("127.0.0.1"))){
   try{udp.setReceiveBufferSize(262144);udp.setSendBufferSize(262144);}catch(SocketException ignored){}
   int port=udp.getLocalPort();
   control.getOutputStream().write(new byte[]{5,0,0,1,127,0,0,1,(byte)(port>>8),(byte)port});
   pool.execute(()->{
    try{control.getInputStream().read();}catch(IOException ignored){}
    finally{udp.close();stop.run();}
   });
   byte[] buffer=new byte[65536];
   DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
   SocketAddress peer=null;
   while(!udp.isClosed()){
    packet.setLength(buffer.length);
    try{udp.receive(packet);}catch(SocketTimeoutException idle){
     channelOut.write(new byte[]{3,0,1,0,0});channelOut.flush();continue;
    }
    if(!packet.getAddress().isLoopbackAddress()||(peer!=null&&!peer.equals(packet.getSocketAddress())))continue;
    byte[] frame=encode(buffer,packet.getLength(),buffer);
    if(frame==null)continue;
    if(peer==null){
     udp.setSoTimeout(20000);
     peer=packet.getSocketAddress();
     final SocketAddress dest=peer;
     pool.execute(()->{
      DataInputStream in=new DataInputStream(channelIn);
      try{
       DatagramPacket reply=new DatagramPacket(new byte[2048],2048,dest);
       while(!udp.isClosed()){
        byte[] response=read(in,reply);
        if(response!=null)udp.send(reply);
       }
      }catch(IOException ignored){}finally{udp.close();}
     });
    }
    prioritize.run();channelOut.write(frame,0,packet.getLength()+1);channelOut.flush();
   }
  }
 }
}
