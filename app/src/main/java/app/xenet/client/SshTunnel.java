package app.xenet.client;
import com.jcraft.jsch.*;import org.json.*;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
import javax.net.ssl.*;
/** High-speed multi-session SSH SOCKS5 tunnel (dual-session pool, AES-GCM/ChaCha20, 512 KiB buffers, smart flushing, optional TLS/SNI). */
public final class SshTunnel implements Closeable {
 private static final String FAST_CIPHERS="aes128-gcm@openssh.com,chacha20-poly1305@openssh.com,aes128-ctr,aes256-gcm@openssh.com,aes256-ctr";
 private static final String FAST_KEX="curve25519-sha256,curve25519-sha256@libssh.org,ecdh-sha2-nistp256,diffie-hellman-group14-sha256";
 private final List<Session> sessions=new CopyOnWriteArrayList<>();
 // A channel opened by the other session proves the destination itself was reachable.
 private volatile Session retryLast;
 private volatile long retryAfter;
 private final ConcurrentMap<Session,AtomicInteger> loads=new ConcurrentHashMap<>();
 private volatile long priorityUntil;
 private void prioritize(){priorityUntil=System.nanoTime()+250000000L;}
 private final AtomicInteger rr=new AtomicInteger();
 private final ServerSocket server;
 private final ExecutorService pool;
 private final AtomicBoolean closed=new AtomicBoolean();
 private final int gatewayPort;
 public final int localPort;

 private SshTunnel(Session primary,ServerSocket server,int localPort,int gatewayPort){
  this.gatewayPort=gatewayPort;
  this.sessions.add(primary);
  this.server=server;this.localPort=localPort;
  this.pool=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"xenet-ssh");t.setDaemon(true);return t;});
  Thread acceptor=new Thread(this::acceptLoop,"xenet-ssh-accept");
  acceptor.setDaemon(true);
  acceptor.start();
 }

 public static SshTunnel start(File keyDir,Profile profile,int localPort,int timeoutMs,boolean dualSession)throws Exception {
  JSONObject out=new JSONArray(profile.outbounds).getJSONObject(0);
  JSONObject s=out.getJSONObject("settings");
  final String host=s.optString("address",profile.host);
  final int port=s.optInt("port",profile.port>0?profile.port:22);
  final String user=s.optString("user","");
  final String password=s.optString("password","");
  final String privateKey=s.optString("privateKey","");
  final String passphrase=s.optString("passphrase","");
  final String sni=s.optString("sni","");
  if(host.isEmpty()||port<1||port>65535)throw new IOException("BAD_HOST");
  if(user.isEmpty())throw new IOException("BAD_SSH_AUTH");
  final int connectTimeout=Math.max(timeoutMs,6000);

  Session primary=openSession(keyDir,host,port,user,password,privateKey,passphrase,sni,connectTimeout);
  ServerSocket server;
  try{
   server=new ServerSocket(localPort,128,InetAddress.getByName("127.0.0.1"));
  }catch(Exception e){
   try{primary.disconnect();}catch(Exception ignored){}
   throw e;
  }
  SshTunnel tunnel=new SshTunnel(primary,server,server.getLocalPort(),s.optInt("udpgwPort",0));
  if(dualSession){
   // Open a 2nd parallel SSH session asynchronously to eliminate TCP head-of-line blocking and boost speed.
   tunnel.pool.execute(()->{
    if(tunnel.closed.get())return;
    try{
     Session secondary=openSession(keyDir,host,port,user,password,privateKey,passphrase,sni,connectTimeout);
     tunnel.sessions.add(secondary);
     if(tunnel.closed.get()){tunnel.sessions.remove(secondary);secondary.disconnect();}
    }catch(Exception ignored){/* server may limit 1 session per user; primary session continues unaffected */}
   });
  }
  return tunnel;
 }

 private static Session openSession(File keyDir,String host,int port,String user,String password,String privateKey,String passphrase,String sni,int connectTimeout)throws Exception {
  JSch jsch=new JSch();
  if(!privateKey.isEmpty()){
   jsch.addIdentity("xenet",privateKey.getBytes(StandardCharsets.UTF_8),null,passphrase.isEmpty()?null:passphrase.getBytes(StandardCharsets.UTF_8));
  }
  Session session=jsch.getSession(user,host,port);
  if(!password.isEmpty())session.setPassword(password);
  ServerKeys keys=new ServerKeys(keyDir,host,port,sni);
  session.setHostKeyRepository(keys);
  session.setConfig("StrictHostKeyChecking","yes");
  session.setConfig("MaxAuthTries","2");
  session.setConfig("PreferredAuthentications",privateKey.isEmpty()?"password,keyboard-interactive":"publickey,password,keyboard-interactive");
  session.setConfig("kex",FAST_KEX);
  session.setConfig("cipher.s2c",FAST_CIPHERS);
  session.setConfig("cipher.c2s",FAST_CIPHERS);
  session.setConfig("compression.s2c","none");
  session.setConfig("compression.c2s","none");
  // Grow the per-channel receive pipe only when a burst fills the initial 32 KiB.
  session.setConfig("max_input_buffer_size","262144");
  session.setServerAliveInterval(20000);
  session.setServerAliveCountMax(3);
  session.setSocketFactory(new SocketFactory(){
   @Override public Socket createSocket(String h,int p)throws IOException {
    Socket sock=new Socket();
    sock.setTcpNoDelay(true);
    sock.setKeepAlive(true);
    try{sock.setReceiveBufferSize(524288);sock.setSendBufferSize(524288);}catch(Exception ignored){}
    try{sock.connect(new InetSocketAddress(h,p),connectTimeout);
    if(sni!=null&&!sni.isEmpty()){
     SSLSocketFactory sf=(SSLSocketFactory)SSLSocketFactory.getDefault();
     SSLSocket ssl=(SSLSocket)sf.createSocket(sock,sni,p,true);
     ssl.setTcpNoDelay(true);
     ssl.setSoTimeout(connectTimeout);
     SSLParameters params=ssl.getSSLParameters();
     params.setEndpointIdentificationAlgorithm("HTTPS");
     ssl.setSSLParameters(params);
     try{ssl.startHandshake();}catch(IOException e){ssl.close();throw e;}
     return ssl;
    }
    return sock;
    }catch(IOException|RuntimeException e){try{sock.close();}catch(IOException ignored){}throw e;}
   }
   @Override public InputStream getInputStream(Socket socket)throws IOException {return socket.getInputStream();}
   @Override public OutputStream getOutputStream(Socket socket)throws IOException {return socket.getOutputStream();}
  });
  try{
   session.connect(connectTimeout);
   return session;
  }catch(Exception e){
   try{session.disconnect();}catch(Exception ignored){}
   if(keys.failure!=null)throw new IOException(keys.failure,e);
   String msg=e.getMessage()==null?"":e.getMessage().toLowerCase(Locale.ROOT);
   if(msg.contains("auth"))throw new IOException("SSH_AUTH_FAILED",e);
   if(msg.contains("timeout")||e.getCause() instanceof SocketTimeoutException)throw new SocketTimeoutException("TIMEOUT");
   if(e.getCause() instanceof UnknownHostException)throw new UnknownHostException(host);
   throw new IOException("SSH_CONNECT",e);
  }
 }

 public boolean isConnected(){
  if(closed.get()||server.isClosed())return false;
  for(Session s:sessions)if(s.isConnected())return true;
  return false;
 }

 private static final class OpenChannel {
  final AtomicInteger weight;
  final ChannelDirectTCPIP channel;
  final InputStream input;
  final OutputStream output;
  OpenChannel(ChannelDirectTCPIP c,AtomicInteger load)throws IOException{
   weight=load;
   channel=c;input=c.getInputStream();output=c.getOutputStream();
  }
 }
 private OpenChannel openChannel(String host,int port)throws Exception{
  Session[] snapshot=sessions.toArray(new Session[0]);
  if(snapshot.length==0)throw new IOException("SSH_CONNECT");
  int start=Math.abs(rr.getAndIncrement()%snapshot.length);
  for(Session session:snapshot)loads.putIfAbsent(session,new AtomicInteger());
  if(snapshot.length==2&&loads.get(snapshot[start]).get()>loads.get(snapshot[1-start]).get())start=1-start;
  if(snapshot.length==2&&snapshot[start]==retryLast&&System.nanoTime()-retryAfter<0)start=1-start;
  Session failed=null;
  for(int i=0;i<snapshot.length;i++){
   Session session=snapshot[(start+i)%snapshot.length];
   if(!session.isConnected())continue;
   AtomicInteger weight=loads.get(session);
   weight.incrementAndGet();
   ChannelDirectTCPIP channel=null;
   try{
    channel=(ChannelDirectTCPIP)session.openChannel("direct-tcpip");
    channel.setHost(host);
    channel.setPort(port);
    channel.setOrgIPAddress("127.0.0.1");
    channel.setOrgPort(0);
    OpenChannel opened=new OpenChannel(channel,weight);
    channel.connect(snapshot.length>1?6500:8000);
    if(failed!=null){
     retryAfter=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
     retryLast=failed;
    }
    return opened;
   }catch(JSchException|IOException|RuntimeException e){
    failed=session;
    weight.decrementAndGet();
    if(channel!=null)channel.disconnect();
   }
  }
  throw new IOException("SSH_CONNECT");
 }

 private void acceptLoop(){
  while(!closed.get()&&isConnected()){
   try{
    Socket client=server.accept();
    client.setTcpNoDelay(true);
    try{client.setReceiveBufferSize(131072);client.setSendBufferSize(131072);}catch(Exception ignored){}
    try{pool.execute(()->handleSocks5(client));}catch(RejectedExecutionException stopped){client.close();break;}
   }catch(Exception e){
    if(closed.get())break;
   }
  }
 }

 private void handleSocks5(Socket client){
  AtomicInteger reservation=null;
  ChannelDirectTCPIP channel=null;
  try{
   client.setSoTimeout(15000);
   DataInputStream in=new DataInputStream(client.getInputStream());
   OutputStream out=client.getOutputStream();
   int ver=in.readUnsignedByte();
   if(ver!=5)return;
   int nMethods=in.readUnsignedByte();
   boolean allowed=false;
   for(int i=0;i<nMethods;i++)if(in.readUnsignedByte()==0)allowed=true;
   if(!allowed){out.write(new byte[]{5,(byte)255});return;}
   out.write(new byte[]{0x05,0x00});
   out.flush();

   int reqVer=in.readUnsignedByte();
   int cmd=in.readUnsignedByte();
   in.readUnsignedByte();
   int atyp=in.readUnsignedByte();
   boolean udp=cmd==3&&gatewayPort>0&&gatewayPort<=65535;
   if(reqVer!=5||(cmd!=1&&!udp)){
    out.write(new byte[]{0x05,0x07,0x00,0x01,0,0,0,0,0,0});
    out.flush();
    return;
   }
   String destHost;
   if(atyp==1){
    byte[] ip=new byte[4];in.readFully(ip);
    destHost=InetAddress.getByAddress(ip).getHostAddress();
   }else if(atyp==3){
    int len=in.readUnsignedByte();
    byte[] dom=new byte[len];in.readFully(dom);
    destHost=new String(dom,StandardCharsets.UTF_8);
   }else if(atyp==4){
    byte[] ip=new byte[16];in.readFully(ip);
    destHost=InetAddress.getByAddress(ip).getHostAddress();
   }else{
    out.write(new byte[]{0x05,0x08,0x00,0x01,0,0,0,0,0,0});
    out.flush();
    return;
   }
   int destPort=in.readUnsignedShort();
   client.setSoTimeout(0);

   prioritize();
   OpenChannel opened;
   try{opened=openChannel(udp?"127.0.0.1":destHost,udp?gatewayPort:destPort);}
   catch(Exception failure){out.write(new byte[]{5,4,0,1,0,0,0,0,0,0});return;}
   reservation=opened.weight;
   channel=opened.channel;
   InputStream chIn=opened.input;
   OutputStream chOut=opened.output;
   if(udp){
    new UdpGateway().serve(client,chIn,chOut,pool,channel::disconnect,this::prioritize);
    return;
   }

   out.write(new byte[]{0x05,0x00,0x00,0x01,0,0,0,0,0,0});
   out.flush();

   final ChannelDirectTCPIP activeCh=channel;
   Future<?> up=pool.submit(()->{
    try{relay(in,chOut,opened.weight);}catch(Exception ignored){}
    finally{try{chOut.close();}catch(Exception ignored){}}
   });
   try{relay(chIn,out,opened.weight);}catch(Exception ignored){}
   finally{
    try{client.shutdownOutput();}catch(Exception ignored){}
    up.cancel(true);
    try{activeCh.disconnect();}catch(Exception ignored){}
   }
  }catch(Exception ignored){
  }finally{
   if(reservation!=null)reservation.decrementAndGet();
   if(channel!=null)try{channel.disconnect();}catch(Exception ignored){}
   try{client.close();}catch(Exception ignored){}
  }
 }

 // Small streams cost one slot. A sustained transfer temporarily carries extra weight.
 private final ArrayBlockingQueue<byte[]> buffers=new ArrayBlockingQueue<>(4);
 void trimBuffers(){buffers.clear();}
 private void relay(InputStream in,OutputStream out,AtomicInteger weight)throws IOException {
  byte[] small=new byte[8192],buf=small;
  int n,total=0,burst=0;
  boolean bulk=false;
  FlowWindow window=new FlowWindow(System.nanoTime());
  try{
   while((n=in.read(buf))!=-1){
    out.write(buf,0,n);
    if(in.available()==0)out.flush();
    if(!bulk&&(total+=n)>=262144){bulk=true;weight.addAndGet(4);}
    if(!bulk)continue;
    long now=System.nanoTime();
    boolean interactive=priorityUntil-now>0;
    if(window.update(now,n,weight.get(),interactive)){
     if(buf==small){buf=buffers.poll();if(buf==null)buf=new byte[65536];}
    }else if(buf!=small){buffers.offer(buf);buf=small;}
    if(!interactive)burst=0;
    else if((burst+=n)>=131072){
     burst=0;
     try{Thread.sleep(1);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
    }
   }
   out.flush();
  }finally{
   if(buf!=small)buffers.offer(buf);
   if(bulk)weight.addAndGet(-4);
  }
 }

 @Override public void close(){
  if(!closed.compareAndSet(false,true))return;
  try{server.close();}catch(Exception ignored){}
  for(Session s:sessions)try{s.disconnect();}catch(Exception ignored){}
  sessions.clear();
  pool.shutdownNow();
 }
}
