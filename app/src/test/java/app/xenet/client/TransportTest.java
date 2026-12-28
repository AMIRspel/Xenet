package app.xenet.client;
import org.junit.*;import static org.junit.Assert.*;import java.net.*;import java.util.concurrent.*;import java.io.*;
/** Actual host sockets test new OkHttp code, not Android VPN or TLS. */
public class TransportTest {
 ServerSocket server;ExecutorService network,closer;ScheduledExecutorService timer;int port;
 @Before public void init()throws Exception{server=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"));network=Executors.newCachedThreadPool();closer=Executors.newCachedThreadPool();timer=Executors.newSingleThreadScheduledExecutor();port=server.getLocalPort();}
 @After public void clean()throws Exception{server.close();network.shutdownNow();closer.shutdownNow();timer.shutdownNow();}
 interface Reply {void send(OutputStream out)throws Exception;}
 void serve(String headers,Reply reply){network.submit(()->{try(Socket socket=server.accept()){socket.setSoTimeout(3000);BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream()));String l;while((l=in.readLine())!=null&&!l.isEmpty()){}OutputStream out=socket.getOutputStream();out.write((headers+"\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));out.flush();reply.send(out);}catch(Exception ignored){}});}
 Profile profile()throws Exception{return Parser.parse("vless://id@example.com:443","");}
 @Test public void actualBytesMeasured()throws Exception{serve("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: "+Net.BYTES,out->{byte[] b=new byte[16384];for(int n=0;n<Net.BYTES;n+=b.length)out.write(b);});Tasks t=new Tasks(closer);Net.Result r=Net.measureAt(profile(),port,t,t.begin("real"),timer,"http://sample.invalid/file");assertEquals(Net.BYTES,r.bytes);assertTrue(r.mbps>0);assertEquals("",r.error);}
 @Test public void httpErrorNotSuccess()throws Exception{serve("HTTP/1.1 503 Unavailable\r\nContent-Length: 0",out->{});Tasks t=new Tasks(closer);Net.Result r=Net.measureAt(profile(),port,t,t.begin("real"),timer,"http://sample.invalid/file");assertEquals("HTTP_503",r.error);assertEquals(-1,r.mbps,0);}
 @Test public void htmlNotSpeedSample()throws Exception{serve("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 0",out->{});Tasks t=new Tasks(closer);Net.Result r=Net.measureAt(profile(),port,t,t.begin("real"),timer,"http://sample.invalid/file");assertEquals("RESPONSE",r.error);}
 @Test public void cancelBlockedRead()throws Exception{CountDownLatch reading=new CountDownLatch(1);serve("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: "+Net.BYTES,out->{out.write(new byte[1024]);out.flush();reading.countDown();Thread.sleep(5000);});Tasks t=new Tasks(closer);Tasks.Job j=t.begin("real");Profile p=profile();Future<Boolean> f=network.submit(()->{try{Net.measureAt(p,port,t,j,timer,"http://sample.invalid/file");return false;}catch(InterruptedException expected){return true;}});assertTrue(reading.await(3,TimeUnit.SECONDS));t.stop();assertTrue(f.get(1,TimeUnit.SECONDS));}

 private Net.Result download(long ping)throws Exception {
  Tasks tasks=new Tasks(closer);
  Net.Result probe=new Net.Result("test",ping,0,-1,ping<0?"TIMEOUT":"");
  return Net.downloadThroughProxy(profile(),port,tasks,tasks.begin("real"),timer,probe,
   "http://sample.invalid/primary","http://sample.invalid/alternate",65536,2000);
 }
 private void forbidden(){
  serve("HTTP/1.1 403 Forbidden\r\nContent-Length: 0",out->{});
 }
 @Test public void blockedPrimaryUsesPartialDownload()throws Exception {
  forbidden();
  serve("HTTP/1.1 206 Partial Content\r\nContent-Type: application/octet-stream\r\nContent-Range: bytes 0-65535/10485760\r\nContent-Length: 65536",out->out.write(new byte[65536]));
  Net.Result r=download(80);
  assertEquals("",r.error);
  assertEquals(80,r.ping);
  assertEquals(65536,r.bytes);
  assertTrue(r.mbps>0);
 }
 @Test public void blockedDownloadsKeepOnlyVerifiedPing()throws Exception {
  forbidden();
  forbidden();
  Net.Result r=download(42);
  assertEquals("",r.error);
  assertEquals(42,r.ping);
  assertEquals(-1,r.mbps,0);
  assertEquals(0,r.bytes);
  assertTrue(Net.rankMeasured(r)>Net.rankMeasured(new Net.Result("slower",90,0,-1,"")));
  assertTrue(Net.rankMeasured(r)<Net.rankMeasured(new Net.Result("measured",500,65536,1,"")));
 }
 @Test public void forbiddenHeadersCannotVerifyTunnel()throws Exception {
  forbidden();
  forbidden();
  Net.Result r=download(-1);
  assertEquals(-1,r.ping);
  assertEquals(Double.NEGATIVE_INFINITY,Net.rankMeasured(r),0);
 }

 @Test public void actualDownloadCanVerifyTunnelWithoutProbe()throws Exception {
  serve("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 65536",out->out.write(new byte[65536]));
  Net.Result r=download(-1);
  assertEquals("",r.error);
  assertTrue(r.ping>0);
  assertTrue(r.mbps>0);
 }
 @Test public void portalCannotVerifyPing()throws Exception {
  serve("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 5",out->out.write("login".getBytes("US-ASCII")));
  Tasks tasks=new Tasks(closer);
  Net.Result r=Net.pingAt(profile(),port,2000,tasks,tasks.begin("ping"),"http://sample.invalid/generate_204");
  assertEquals(-1,r.ping);
  assertFalse(r.error.isEmpty());
 }

 @Test public void verificationUsesBinaryFallbackAfterBothTestsBlocked()throws Exception{
  serve("HTTP/1.1 403 Forbidden\r\nContent-Length: 0",out->{});
  serve("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 4",out->out.write("html".getBytes("US-ASCII")));
  serve("HTTP/1.1 206 Partial Content\r\nContent-Type: application/octet-stream\r\nContent-Length: 32768",out->out.write(new byte[32768]));
  Tasks tasks=new Tasks(closer);
  assertTrue(Net.verifyEndpoints(profile(),port,tasks,tasks.begin("smart"),timer,
   new String[]{"http://local.invalid/denied","http://local.invalid/portal"},new String[]{"http://local.invalid/file"}));
 }
 @Test public void verificationRejectsLoginPage()throws Exception{
  serve("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 5",out->out.write("login".getBytes("US-ASCII")));
  Tasks tasks=new Tasks(closer);
  assertFalse(Net.verifyEndpoints(profile(),port,tasks,tasks.begin("smart"),timer,
   new String[]{"http://local.invalid/ping"},new String[0]));
 }

 @Test public void smartProbeMeasuresLatencyDuringDownload()throws Exception{
  String ok="HTTP/1.1 204 No Content\r\nContent-Length: 0";
  serve(ok,out->{});
  serve(ok,out->{});
  serve("HTTP/1.1 403 Forbidden\r\nContent-Length: 0",out->{});
  CountDownLatch underLoad=new CountDownLatch(1);
  serve("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 65536",out->{
   out.write(new byte[16384]);out.flush();
   if(!underLoad.await(3,TimeUnit.SECONDS))throw new IOException("missing concurrent probe");
   Thread.sleep(100);
   out.write(new byte[49152]);
  });
  serve(ok,out->underLoad.countDown());
  Tasks tasks=new Tasks(closer);
  String ping="http://test.invalid/ping";
  SmartSelector.Sample s=Net.smartEndpoints(profile(),port,2000,tasks,tasks.begin("smart"),timer,true,false,
   new Semaphore(1),ping,ping,"http://test.invalid/blocked","http://test.invalid/body");
  assertTrue(s.valid());
  assertTrue(s.loaded>0);
  assertTrue(s.result.mbps>0);
  assertEquals(65536,s.result.bytes);
  s.result.loaded=s.loaded;
  assertEquals(s.loaded,Net.Result.from(s.result.json()).loaded);
 }
}
