package app.xenet.client;

import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.UserInfo;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

/** One trusted key per endpoint, independent of subscription updates. */
final class ServerKeys implements HostKeyRepository {
 private final File file;
 volatile String failure;

 ServerKeys(File directory,String host,int port,String sni)throws Exception{
  String endpoint="["+host.toLowerCase(Locale.ROOT)+"]:"+port+"|"+sni.toLowerCase(Locale.ROOT);
  byte[] digest=MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8));
  StringBuilder name=new StringBuilder();
  for(byte b:digest)name.append(String.format(Locale.ROOT,"%02x",b&255));
  file=new File(directory,name.toString());
 }

 @Override public int check(String host,byte[] key){
  synchronized(ServerKeys.class){
   try{
    File dir=file.getParentFile();
    if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
    if(file.createNewFile()){
     try(FileOutputStream out=new FileOutputStream(file)){
      out.write(key);
      out.getFD().sync();
     }catch(IOException e){file.delete();throw e;}
     return OK;
    }
    try(FileInputStream in=new FileInputStream(file)){
     if(Arrays.equals(Store.read(in,65536),key))return OK;
    }
    failure="SSH_HOST_KEY_CHANGED";
   }catch(Exception e){failure="SSH_HOST_KEY_STORE";}
   return CHANGED;
  }
 }

 // JSch may query its host list. Only check() can persist a first key.
 public HostKey[] getHostKey(){return new HostKey[0];}
 public HostKey[] getHostKey(String host,String type){return getHostKey();}
 public String getKnownHostsRepositoryID(){return "Xenet";}
 public void add(HostKey key,UserInfo user){}
 public void remove(String host,String type){}
 public void remove(String host,String type,byte[] key){}
}
