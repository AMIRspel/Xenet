package app.xenet.client;
import java.util.*;import org.json.*;
/** Rank only within a group. Valid measured downloads first, then valid real pings, then untested, then failures. */
final class SpeedRanker {
 static int category(JSONObject r){
  if(r==null)return 2;
  if(!r.optString("error").isEmpty())return 3;
  double s=r.optDouble("mbps",-1);
  if(s>=0&&!Double.isNaN(s)&&!Double.isInfinite(s))return 0;
  long p=r.optLong("ping",-1);
  if(p>=0)return 1;
  return 3;
 }
 static String qualityLabel(JSONObject r){
  if(r==null||!r.optString("error").isEmpty())return "";
  double s=r.optDouble("mbps",-1);
  long p=r.optLong("ping",-1);
  if(s>=0&&!Double.isNaN(s)&&!Double.isInfinite(s)){
   if(s>=15.0&&(p<0||p<=250))return "Fast";
   if(s>=5.0&&(p<0||p<=500))return "Good";
   if(s>=1.0)return "Fair";
   return "Slow";
  }
  if(p>=0){
   if(p<=150)return "Fast";
   if(p<=350)return "Good";
   if(p<=700)return "Fair";
   return "Slow";
  }
  return "";
 }
 static List<Profile> sort(List<Profile> source,Map<String,JSONObject> results){
  List<Profile> copy=new ArrayList<>(source);
  Collections.sort(copy,(a,b)->{
   JSONObject x=results.get(a.id),y=results.get(b.id);
   int cx=category(x),cy=category(y);
   if(cx!=cy)return Integer.compare(cx,cy);
   if(cx==0){
    int speed=Double.compare(y.optDouble("mbps"),x.optDouble("mbps"));
    if(speed!=0)return speed;
    long xp=x.optLong("ping",-1),yp=y.optLong("ping",-1);
    return Long.compare(xp<0?Long.MAX_VALUE:xp,yp<0?Long.MAX_VALUE:yp);
   }
   if(cx==1){
    long xp=x.optLong("ping",-1),yp=y.optLong("ping",-1);
    return Long.compare(xp<0?Long.MAX_VALUE:xp,yp<0?Long.MAX_VALUE:yp);
   }
   return 0;
  });
  return copy;
 }
}
