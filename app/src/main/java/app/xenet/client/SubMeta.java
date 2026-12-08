package app.xenet.client;

import org.json.JSONObject;
import java.util.Locale;

/** Parses and formats standard Subscription-Userinfo headers (upload, download, total, expire). */
public final class SubMeta {
 public final long upload, download, total, expire; // expire in Unix seconds

 public SubMeta(long upload,long download,long total,long expire){
  this.upload=Math.max(0,upload);
  this.download=Math.max(0,download);
  this.total=Math.max(0,total);
  this.expire=Math.max(0,expire);
 }

 public boolean hasAny(){return upload>0||download>0||total>0||expire>0;}

 public static SubMeta parse(String header){
  if(header==null||header.trim().isEmpty())return new SubMeta(0,0,0,0);
  long up=0,down=0,tot=0,exp=0;
  for(String part:header.split(";")){
   String[] kv=part.trim().split("=",2);
   if(kv.length!=2)continue;
   String k=kv[0].trim().toLowerCase(Locale.ROOT);
   long v=parseLongSafe(kv[1].trim());
   if(v<0)continue;
   switch(k){
    case "upload":up=v;break;
    case "download":down=v;break;
    case "total":tot=v;break;
    case "expire":exp=v;break;
   }
  }
  return new SubMeta(up,down,tot,exp);
 }

 private static long parseLongSafe(String s){
  if(s==null||s.isEmpty())return -1;
  try{return Long.parseLong(s);}catch(Exception ignored){}
  try{double d=Double.parseDouble(s);return d>=0?(long)d:-1;}catch(Exception ignored){}
  return -1;
 }

 public void writeTo(JSONObject group){
  if(group==null||!hasAny())return;
  try{
   group.put("upload",upload).put("download",download).put("total",total).put("expire",expire);
  }catch(Exception ignored){}
 }

 public static SubMeta fromGroup(JSONObject g){
  if(g==null)return new SubMeta(0,0,0,0);
  return new SubMeta(g.optLong("upload",0),g.optLong("download",0),g.optLong("total",0),g.optLong("expire",0));
 }

 public float usageRatio(){
  if(total<=0)return -1f;
  double used=(double)(upload+download);
  return (float)Math.min(1.0,Math.max(0.0,used/(double)total));
 }

 public boolean isExpired(long nowMs){
  return expire>0&&expire*1000L<nowMs;
 }

 public String formatSummary(long nowMs){
  if(!hasAny())return "";
  StringBuilder sb=new StringBuilder();
  long used=upload+download;
  if(total>0){
   sb.append(formatBytes(used)).append(" / ").append(formatBytes(total));
  }else if(used>0){
   sb.append(formatBytes(used)).append(" used");
  }
  if(expire>0){
   long diffMs=expire*1000L-nowMs;
   if(sb.length()>0)sb.append(" · ");
   if(diffMs<=0){
    sb.append("Expired");
   }else{
    long days=diffMs/86_400_000L;
    long hours=(diffMs%86_400_000L)/3_600_000L;
    if(days>=1)sb.append(days).append("d left");
    else sb.append(Math.max(1,hours)).append("h left");
   }
  }
  return sb.toString();
 }

 public static String formatBytes(long b){
  if(b<1024L)return b+" B";
  double kb=b/1024.0;
  if(kb<1024.0)return String.format(Locale.US,"%.0f KB",kb);
  double mb=kb/1024.0;
  if(mb<1024.0)return String.format(Locale.US,"%.1f MB",mb);
  double gb=mb/1024.0;
  if(gb<1024.0)return String.format(Locale.US,"%.1f GB",gb);
  return String.format(Locale.US,"%.2f TB",gb/1024.0);
 }
}
