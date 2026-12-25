package app.xenet.client;

/** Per-direction throughput window with separate grow and shrink thresholds. */
final class FlowWindow {
 private long start;
 private int bytes;
 private boolean large;
 FlowWindow(long now){start=now;}
 boolean update(long now,int n,int load,boolean interactive){
  bytes+=n;
  long elapsed=now-start;
  if(interactive||load>16||elapsed>1000000000L)large=false;
  else if(elapsed>=200000000L||bytes>=262144){
   long rate=bytes*1000000000L/Math.max(1L,elapsed);
   if(rate>=1048576)large=true;
   else if(rate<262144)large=false;
  }else return large;
  start=now;bytes=0;
  return large;
 }
}
