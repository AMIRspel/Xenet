package app.xenet.client;
import com.jcraft.jsch.*;import org.json.*;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** High-speed multiplexed SSH dynamic SOCKS5 tunnel using modern JSch (AES-GCM / ChaCha20, TCP_NODELAY, 64 KiB buffers). */
public final class SshTunnel implements Closeable {
 private static final String FAST_CIPHERS="aes128-gcm@openssh.com,aes128-ctr,aes256-gcm@openssh.com,aes256-ctr,chacha20-poly1305@openssh.com";
 private final Session session;
 private final ServerSocket server;
 private final ExecutorService pool;
 private final AtomicBoolean closed=new AtomicBoolean();
 public final int localPort;

 private SshTunnel(Session session,ServerSocket server,int localPort){
  this.session=session;this.server=server;this.localPort=localPort;
  this.pool=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"xenet-ssh");t.setDaemon(true);return t;});
  Thread acceptor=new Thread(this::acceptLoop,"xenet-ssh-accept");
  acceptor.setDaemon(true);
  acceptor.start();
 }

 public static SshTunnel start(Profile profile,int localPort,int timeoutMs)throws Exception {
  JSONObject out=new JSONArray(profile.outbounds).getJSONObject(0);
  JSONObject s=out.getJSONObject("settings");
  String host=s.optString("address",profile.host);
  int port=s.optInt("port",profile.port>0?profile.port:22);
  String user=s.optString("user","");
  String password=s.optString("password","");
  String privateKey=s.optString("privateKey","");
  String passphrase=s.optString("passphrase","");
  if(host.isEmpty()||port<1||port>65535)throw new IOException("BAD_HOST");
  if(user.isEmpty())throw new IOException("BAD_SSH_AUTH");

  JSch jsch=new JSch();
  if(!privateKey.isEmpty()){
   jsch.addIdentity("xenet",privateKey.getBytes(StandardCharsets.UTF_8),null,passphrase.isEmpty()?null:passphrase.getBytes(StandardCharsets.UTF_8));
  }
  Session session=jsch.getSession(user,host,port);
  if(!password.isEmpty())session.setPassword(password);
  session.setConfig("StrictHostKeyChecking","no");
  session.setConfig("PreferredAuthentications",privateKey.isEmpty()?"password,keyboard-interactive":"publickey,password,keyboard-interactive");
  session.setConfig("cipher.s2c",FAST_CIPHERS);
  session.setConfig("cipher.c2s",FAST_CIPHERS);
  session.setConfig("compression.s2c","none");
  session.setConfig("compression.c2s","none");
  session.setServerAliveInterval(25000);
  session.setServerAliveCountMax(3);
  final int connectTimeout=Math.max(timeoutMs,6000);
  session.setSocketFactory(new SocketFactory(){
   @Override public Socket createSocket(String h,int p)throws IOException {
    Socket sock=new Socket();
    sock.setTcpNoDelay(true);
    sock.setKeepAlive(true);
    try{sock.setReceiveBufferSize(262144);sock.setSendBufferSize(262144);}catch(Exception ignored){}
    sock.connect(new InetSocketAddress(h,p),connectTimeout);
    return sock;
   }
   @Override public InputStream getInputStream(Socket socket)throws IOException {return socket.getInputStream();}
   @Override public OutputStream getOutputStream(Socket socket)throws IOException {return socket.getOutputStream();}
  });
  try{
   session.connect(connectTimeout);
  }catch(Exception e){
   try{session.disconnect();}catch(Exception ignored){}
   String msg=e.getMessage()==null?"":e.getMessage().toLowerCase(Locale.ROOT);
   if(msg.contains("auth"))throw new IOException("SSH_AUTH_FAILED",e);
   if(msg.contains("timeout")||e.getCause() instanceof SocketTimeoutException)throw new SocketTimeoutException("TIMEOUT");
   if(e.getCause() instanceof UnknownHostException)throw new UnknownHostException(host);
   throw new IOException("SSH_CONNECT",e);
  }
  ServerSocket server;
  try{
   server=new ServerSocket(localPort,64,InetAddress.getByName("127.0.0.1"));
  }catch(Exception e){
   try{session.disconnect();}catch(Exception ignored){}
   throw e;
  }
  return new SshTunnel(session,server,localPort);
 }

 public boolean isConnected(){return !closed.get()&&session.isConnected()&&!server.isClosed();}

 private void acceptLoop(){
  while(!closed.get()&&session.isConnected()){
   try{
    Socket client=server.accept();
    client.setTcpNoDelay(true);
    pool.execute(()->handleSocks5(client));
   }catch(Exception e){
    if(closed.get())break;
   }
  }
 }

 private void handleSocks5(Socket client){
  ChannelDirectTCPIP channel=null;
  try{
   client.setSoTimeout(15000);
   DataInputStream in=new DataInputStream(client.getInputStream());
   OutputStream out=client.getOutputStream();
   int ver=in.readUnsignedByte();
   if(ver!=5)return;
   int nMethods=in.readUnsignedByte();
   for(int i=0;i<nMethods;i++)in.readUnsignedByte();
   out.write(new byte[]{0x05,0x00});
   out.flush();

   int reqVer=in.readUnsignedByte();
   int cmd=in.readUnsignedByte();
   in.readUnsignedByte(); // rsv
   int atyp=in.readUnsignedByte();
   if(reqVer!=5||cmd!=1){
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

   channel=(ChannelDirectTCPIP)session.openChannel("direct-tcpip");
   channel.setHost(destHost);
   channel.setPort(destPort);
   channel.setOrgIPAddress("127.0.0.1");
   channel.setOrgPort(0);
   InputStream chIn=channel.getInputStream();
   OutputStream chOut=channel.getOutputStream();
   channel.connect(10000);

   out.write(new byte[]{0x05,0x00,0x00,0x01,0,0,0,0,0,0});
   out.flush();

   final ChannelDirectTCPIP activeCh=channel;
   Future<?> up=pool.submit(()->{
    try{relay(in,chOut);}catch(Exception ignored){}
    finally{try{chOut.close();}catch(Exception ignored){}}
   });
   try{relay(chIn,out);}catch(Exception ignored){}
   finally{
    try{client.shutdownOutput();}catch(Exception ignored){}
    up.cancel(true);
    try{activeCh.disconnect();}catch(Exception ignored){}
   }
  }catch(Exception ignored){
  }finally{
   if(channel!=null)try{channel.disconnect();}catch(Exception ignored){}
   try{client.close();}catch(Exception ignored){}
  }
 }

 private static void relay(InputStream in,OutputStream out)throws IOException {
  byte[] buf=new byte[65536];
  int n;
  while((n=in.read(buf))!=-1){
   out.write(buf,0,n);
   out.flush();
  }
 }

 @Override public void close(){
  if(!closed.compareAndSet(false,true))return;
  try{server.close();}catch(Exception ignored){}
  try{session.disconnect();}catch(Exception ignored){}
  pool.shutdownNow();
 }
}
