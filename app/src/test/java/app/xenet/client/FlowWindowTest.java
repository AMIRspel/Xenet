package app.xenet.client;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public class FlowWindowTest {
 @Test public void adaptToPressureAndIdle(){
  FlowWindow w=new FlowWindow(0);
  assertTrue(w.update(100000000,262144,1,false));
  assertFalse(w.update(400000000,4096,1,false));
  assertTrue(w.update(500000000,262144,1,false));
  assertFalse(w.update(501000000,100,1,true));
  assertFalse(w.update(550000000,262144,17,false));
  assertFalse(w.update(1800000000,262144,1,false));
 }
 @Test public void rotateRoutesWithoutDroppingActivePeer()throws Exception{
  UdpGateway gateway=new UdpGateway();
  byte[] first={0,0,0,1,127,0,0,1,0,1,42};
  for(int i=1;i<=1024;i++){
   byte[] packet=first.clone();
   packet[8]=(byte)(i>>8);packet[9]=(byte)i;
   byte[] frame=gateway.encode(packet,packet.length);
   assertEquals(2,frame[2]);
   assertArrayEquals(Arrays.copyOfRange(packet,4,11),Arrays.copyOfRange(frame,5,12));
   assertEquals(0,gateway.encode(first,first.length)[2]);
  }
 }
}
