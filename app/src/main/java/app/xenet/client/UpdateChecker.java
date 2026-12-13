package app.xenet.client;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONObject;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.concurrent.TimeUnit;

/** Checks GitHub Releases API for newer Xenet versions. */
public final class UpdateChecker {
 public static final String LATEST_API="https://api.github.com/repos/AMIRspel/Xenet/releases/latest";
 public static final String RELEASES_URL="https://github.com/AMIRspel/Xenet/releases/latest";

 public static final class Result {
  public final boolean ok, updateAvailable;
  public final String currentVersion, latestVersion, releaseUrl, error;
  public Result(boolean ok,boolean updateAvailable,String currentVersion,String latestVersion,String releaseUrl,String error){
   this.ok=ok;this.updateAvailable=updateAvailable;this.currentVersion=currentVersion;this.latestVersion=latestVersion;this.releaseUrl=releaseUrl;this.error=error;
  }
 }

 public static Result check(String currentVersion,int proxyPort){
  if(proxyPort>0){
   Result viaProxy=fetch(currentVersion,proxyPort);
   if(viaProxy.ok)return viaProxy;
  }
  return fetch(currentVersion,0);
 }

 private static Result fetch(String currentVersion,int proxyPort){
  try{
   OkHttpClient.Builder b=Net.CLIENT.newBuilder().connectTimeout(8,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS).followRedirects(true);
   if(proxyPort>0)b.proxy(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",proxyPort)));
   Request req=new Request.Builder().url(LATEST_API).header("Accept","application/vnd.github+json").header("User-Agent","Xenet/"+currentVersion).build();
   try(Response r=b.build().newCall(req).execute()){
    if(!r.isSuccessful()||r.body()==null)return new Result(false,false,currentVersion,"",RELEASES_URL,"HTTP_"+r.code());
    String body=new String(Store.read(r.body().byteStream(),256*1024),"UTF-8");
    JSONObject o=new JSONObject(body);
    String tag=o.optString("tag_name","").trim();
    String url=o.optString("html_url",RELEASES_URL).trim();
    if(url.isEmpty())url=RELEASES_URL;
    if(tag.isEmpty())return new Result(false,false,currentVersion,"",RELEASES_URL,"BAD_RESPONSE");
    boolean newer=isNewer(tag,currentVersion);
    return new Result(true,newer,currentVersion,tag,url,"");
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
}
