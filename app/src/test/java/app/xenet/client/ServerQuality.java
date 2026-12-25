package app.xenet.client;

import java.io.*;
import java.net.*;
import java.util.concurrent.ThreadLocalRandom;

/** Short DNS round trips via the same loopback Xray SOCKS association as the tunnel. */
final class ServerQuality {
 static final int COUNT=5;
 static double score(long ping,double speed,int jitter,int loss){
  return Math.min(30,Math.max(0,speed))*3-Math.max(1,ping)-2*Math.max(0,jitter)-4*(loss<0?50:loss);
 }
 static int[] summarize(long[] times){
  int ok=0;long prev=-1,sum=0;
  for(long t:times)if(t>=0){if(prev>=0)sum+=Math.abs(t-prev);prev=t;ok++;}
  return new int[]{ok<2?-1:(int)(sum/(ok-1)),100*(times.length-ok)/times.length};
 }
 static void probe(Net.Result result,int port,String dns,Tasks.Job job)throws InterruptedException{
  long[] times={-1,-1,-1,-1,-1};
  InetAddress local;
  try(Socket control=new Socket(Proxy.NO_PROXY)){
   local=InetAddress.getByAddress(new byte[]{127,0,0,1});
   control.connect(new InetSocketAddress(local,port),800);control.setSoTimeout(800);
   DataInputStream in=new DataInputStream(control.getInputStream());
   OutputStream out=control.getOutputStream();
   out.write(new byte[]{5,1,0});if(in.readUnsignedShort()!=0x0500)return;
   out.write(new byte[]{5,3,0,1,0,0,0,0,0,0});
   if(in.readInt()!=0x05000001)return;
   in.readInt();int relay=in.readUnsignedShort();if(relay==0)return;
   try(DatagramSocket socket=new DatagramSocket(new InetSocketAddress(local,0))){
    socket.connect(local,relay);
    byte[] q={0,0,0,1,0,0,0,0,0,53,0,0,1,0,0,1,0,0,0,0,0,0,7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
    System.arraycopy(InetAddress.getByName(dns).getAddress(),0,q,4,4);
    long end=System.nanoTime()+2400000000L;
    int base=ThreadLocalRandom.current().nextInt(65536);
    int sent=0;
    for(int i=0;i<COUNT;i++){
     job.check();long start=System.nanoTime();if(start>=end)break;
     q[10]=(byte)((base+i)>>8);q[11]=(byte)(base+i);
     socket.send(new DatagramPacket(q,q.length));sent++;
     long until=Math.min(end,start+700000000L);
     byte[] b=new byte[512];
     DatagramPacket response=new DatagramPacket(b,b.length);
     while(System.nanoTime()<until){
      socket.setSoTimeout((int)Math.max(1,(until-System.nanoTime())/1000000));
      response.setLength(b.length);
      try{socket.receive(response);}catch(SocketTimeoutException timeout){break;}
      if(response.getLength()>=22&&b[3]==1&&b[9]==53&&b[10]==q[10]&&b[11]==q[11]&&(b[12]&128)!=0){
       times[i]=(System.nanoTime()-start)/1000000;break;
      }
     }
    }
    if(sent>0){
     int[] stats=summarize(java.util.Arrays.copyOf(times,sent));
     result.jitter=stats[0];result.loss=stats[1];
    }
   }
  }catch(IOException ignored){/* A TCP-only profile remains eligible. */}
 }
}
