package app.xenet.client;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import android.content.Context;
import android.os.Build;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.TimeUnit;

/** Checks GitHub Releases API for newer Xenet versions. */
public final class UpdateChecker {
 public static final String LATEST_API="https://api.github.com/repos/AMIRspel/Xenet/releases/latest";
 public static final String RELEASES_URL="https://github.com/AMIRspel/Xenet/releases/latest";

 public static final class Result {
  String notes="",asset="",digest=""; long size;
  public final boolean ok, updateAvailable;
  public final String currentVersion, latestVersion, releaseUrl, error;
  public Result(boolean ok,boolean updateAvailable,String currentVersion,String latestVersion,String releaseUrl,String error){
   this.ok=ok;this.updateAvailable=updateAvailable;this.currentVersion=currentVersion;this.latestVersion=latestVersion;this.releaseUrl=releaseUrl;this.error=error;
  }
 }

 public static Result check(String currentVersion,int proxyPort){
  // A failed proxy must not silently change the route.
  if(proxyPort<0||proxyPort>65535)return new Result(false,false,currentVersion,"",RELEASES_URL,"BAD_PORT");
  try{
   OkHttpClient.Builder b=Net.CLIENT.newBuilder().connectTimeout(8,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS);
   if(proxyPort>0)b.proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",proxyPort)));
   Request req=new Request.Builder().url(LATEST_API).header("Accept","application/vnd.github+json").header("User-Agent","Xenet/"+currentVersion).build();
   try(Response r=b.build().newCall(req).execute()){
    if(!r.isSuccessful()||r.body()==null)return new Result(false,false,currentVersion,"",RELEASES_URL,"HTTP_"+r.code());
    String body=new String(Store.read(r.body().byteStream(),256*1024),"UTF-8");
    JSONObject o=new JSONObject(body);
    String tag=o.optString("tag_name","").trim();
    if(tag.isEmpty())return new Result(false,false,currentVersion,"",RELEASES_URL,"BAD_RESPONSE");
    boolean newer=isNewer(tag,currentVersion);
    Result result=new Result(true,newer,currentVersion,tag,RELEASES_URL,"");
    result.notes=o.optString("body","").trim();
    if(newer)selectAsset(result,o.optJSONArray("assets"),Build.SUPPORTED_ABIS);
    return result;
   }
  }catch(Exception e){
   return new Result(false,false,currentVersion,"",RELEASES_URL,Net.error(e));
  }
 }

 /** Semantic version comparison: returns true if latest > current (ignoring leading 'v'). */
 public static boolean isNewer(String latest,String current){
  int[] a=parseSemver(latest),b=parseSemver(current);
  for(int i=0;i<3;i++){
   if(a[i]!=b[i])return a[i]>b[i];
  }
  return false;
 }

 static int[] parseSemver(String v){
  int[] out=new int[]{0,0,0};
  if(v==null)return out;
  String clean=v.trim();
  if(clean.startsWith("v")||clean.startsWith("V"))clean=clean.substring(1);
  int dash=clean.indexOf('-');if(dash>=0)clean=clean.substring(0,dash);
  String[] parts=clean.split("\\.");
  for(int i=0;i<Math.min(3,parts.length);i++){
   try{out[i]=Integer.parseInt(parts[i].replaceAll("[^0-9]",""));}catch(Exception ignored){}
  }
  return out;
 }
 static void selectAsset(Result r,JSONArray assets,String[] abis){
  if(assets==null||!r.latestVersion.matches("v?[0-9]+[.][0-9]+[.][0-9]+"))return;
  String version=r.latestVersion.replaceFirst("^v","");
  for(String abi:new String[]{abis.length>0?abis[0]:"universal","universal"}){
   String name="Xenet-"+version+"-"+abi+".apk";
   for(int i=0;i<assets.length();i++){
    JSONObject a=assets.optJSONObject(i);
    if(a==null||!name.equals(a.optString("name")))continue;
    long size=a.optLong("size");
    String hash=a.optString("digest");
    if(size<=0||size>200*1024*1024||!hash.matches("sha256:[0-9a-f]{64}"))continue;
    r.asset=name;r.size=size;r.digest=hash.substring(7);return;
   }
  }
 }
 static synchronized boolean cached(Context c,Result r){
  File f=UpdateProvider.apk(c);
  if(r.asset.isEmpty()||!f.isFile()||f.length()!=r.size)return false;
  try(InputStream in=new FileInputStream(f)){
   MessageDigest sha=MessageDigest.getInstance("SHA-256");
   byte[] buf=new byte[65536];
   for(int n;(n=in.read(buf))!=-1;)sha.update(buf,0,n);
   if(!String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,sha.digest())).equals(r.digest))return false;
   UpdateProvider.verify(c,f,r.latestVersion);
   return true;
  }catch(Exception e){return false;}
 }
 interface Progress {void show(int percent);}
 static synchronized void download(Context context,Result r,int proxy,Progress progress)throws Exception{
  if(r.asset.isEmpty()||proxy<0||proxy>65535)throw new IOException();
  OkHttpClient.Builder b=Net.CLIENT.newBuilder().callTimeout(10,TimeUnit.MINUTES).readTimeout(40,TimeUnit.SECONDS).followRedirects(true)
    .addNetworkInterceptor(chain->{
     okhttp3.HttpUrl u=chain.request().url();
     if(!u.isHttps()||u.port()!=443||!(u.host().equals("github.com")||u.host().equals("release-assets.githubusercontent.com")||u.host().equals("objects.githubusercontent.com")))throw new IOException();
     return chain.proceed(chain.request());
    });
  if(proxy>0)b.proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",proxy)));
  Request req=new Request.Builder().url("https://github.com/AMIRspel/Xenet/releases/download/"+r.latestVersion+"/"+r.asset).build();
  File part=File.createTempFile("update-",".apk",context.getCacheDir());
  try{
   MessageDigest sha=MessageDigest.getInstance("SHA-256");
   long count=0;int last=-1;
   try(Response response=b.build().newCall(req).execute();FileOutputStream out=new FileOutputStream(part)){
    if(response.code()!=200||response.body()==null)throw new IOException();
    InputStream in=response.body().byteStream();
    byte[] buf=new byte[65536];
    for(int n;(n=in.read(buf))!=-1;){
     count+=n;if(count>r.size)throw new IOException();
     sha.update(buf,0,n);out.write(buf,0,n);
     int percent=(int)(count*100/r.size);
     if(last!=percent){last=percent;progress.show(percent);}
    }
   }
   String hash=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,sha.digest()));
   if(count!=r.size||!hash.equals(r.digest))throw new IOException();
   UpdateProvider.verify(context,part,r.latestVersion);
   if(!part.renameTo(UpdateProvider.apk(context)))throw new IOException();
  }finally{part.delete();}
 }
}
