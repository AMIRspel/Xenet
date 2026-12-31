package app.xenet.client;

import java.util.concurrent.*;
import java.net.*;
import java.io.IOException;
import okhttp3.*;

final class TunnelHealth {
 private int misses;
 private boolean repaired;
 private Future<Boolean> pending;
 private long next;

 boolean sample(boolean ok){
  if(ok){misses=0;repaired=false;return false;}
  if(++misses<3||repaired)return false;
  repaired=true;
  return true;
 }

 void reset(long now){
  schedule(now+25000);
 }

 void networkChanged(long now){
  // Ignore any result from the old path and verify the new one immediately.
  schedule(now);
 }

 private void schedule(long when){
  if(pending!=null)pending.cancel(true);
  pending=null;
  misses=0;
  next=when;
 }

 boolean check(long now,ExecutorService pool,int port,String key)throws Exception{
  if(pending!=null&&pending.isDone()){
   boolean ok=pending.get();
   pending=null;
   boolean repair=sample(ok);
   next=now+(ok||repaired?60000:10000);
   return repair;
  }
  if(pending==null&&now>=next)pending=pool.submit(()->probe(port,key));
  return false;
 }

 private static boolean probe(int port,String key){
  OkHttpClient client=Net.CLIENT.newBuilder()
    .connectionPool(new ConnectionPool(0,1,TimeUnit.SECONDS))
    .proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",port)))
    .callTimeout(4,TimeUnit.SECONDS).build();
  String primary=Net.resolvePingUrl(key);
  for(String url:new String[]{primary,primary.equals(Net.PING_URL_FALLBACK)?Net.PING_URL_PRIMARY:Net.PING_URL_FALLBACK}){
   if(Thread.currentThread().isInterrupted())return false;
   try(Response response=client.newCall(new Request.Builder().url(url).build()).execute()){
    if(response.code()==204||response.code()==200)return true;
   }catch(IOException ignored){}
  }
  return false;
 }
}
