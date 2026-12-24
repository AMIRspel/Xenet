package app.xenet.client;

import org.json.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class ConnectionHistory {
 static final long DAY=86400000L;
 static final int LIMIT=1200;
 static String key(String value){
  try{
   byte[] digest=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
   StringBuilder b=new StringBuilder();
   for(int i=0;i<16;i++)b.append(Integer.toHexString((digest[i]&255)+256).substring(1));
   return b.toString();
  }catch(Exception e){throw new IllegalStateException(e);}
 }
 static String server(Profile p){return key(p.group+"\0"+p.outbounds);}
 static void prune(JSONObject data,long now)throws Exception{
  JSONArray old=data.optJSONArray("history");
  if(old==null)return;
  Set<String> valid=new HashSet<>();
  for(Profile p:Store.profiles(data))valid.add(server(p));
  JSONArray kept=new JSONArray();
  for(int i=Math.max(0,old.length()-LIMIT);i<old.length();i++){
   JSONObject o=old.optJSONObject(i);
   if(o!=null&&now>=o.optLong("at")&&now-o.optLong("at")<7*DAY&&valid.contains(o.optString("server")))kept.put(o);
  }
  if(kept.length()==0)data.remove("history");else data.put("history",kept);
 }
 static void append(JSONObject d,String network,String server,String event,long seconds,Net.Result r)throws Exception{
  if(network.isEmpty()||new ConnectionOptions(d.optJSONObject("options")).disableLearning)return;
  JSONObject o=Parser.obj("at",System.currentTimeMillis(),"network",network,"server",server,"event",event,"seconds",seconds);
  if(r!=null)o.put("ping",r.ping).put("mbps",r.mbps).put("loss",r.loss).put("jitter",r.jitter);
  JSONArray h=d.optJSONArray("history");
  if(h==null){h=new JSONArray();d.put("history",h);}
  h.put(o);
 }
 private static class Stats {double sum,weight;long last;}
 final Map<String,Double> bias=new HashMap<>();
 int first;
 ConnectionHistory(List<Profile> profiles,JSONObject data,String network,boolean shared,long now){
  first=profiles.size();
  JSONArray h=data.optJSONArray("history");
  if(network.isEmpty()||h==null)return;
  Map<String,Stats> records=new HashMap<>();
  for(int i=0;i<h.length();i++){
   JSONObject o=h.optJSONObject(i);
   if(o==null||(!shared&&!network.equals(o.optString("network"))))continue;
   long at=o.optLong("at");
   if(at>now||now-at>=7*DAY)continue;
   double value;
   switch(o.optString("event")){
    case "test":
     double score=ServerQuality.score(o.optLong("ping"),o.optDouble("mbps",0),o.optInt("jitter",-1),o.optInt("loss",-1));
     value=Math.max(-110,Math.min(80,65+score/3));break;
    case "session":value=15+Math.min(55,o.optLong("seconds")/10.0);break;
    case "failure":value=-130;break;
    case "drop":value=-115+Math.min(60,o.optLong("seconds")/20.0);break;
    default:continue;
   }
   double weight=Math.pow(2,-(now-at)/(2.0*DAY));
   Stats s=records.computeIfAbsent(o.optString("server"),k->new Stats());
   s.sum+=value*weight;s.weight+=weight;s.last=Math.max(s.last,at);
  }
  Map<String,Long> last=new HashMap<>();
  int known=0;
  for(Profile p:profiles){
   Stats s=records.get(server(p));if(s==null)continue;
   bias.put(p.id,s.sum/(s.weight+0.5));last.put(p.id,s.last);
   if(now-s.last<DAY&&bias.get(p.id)>0)known++;
  }
  if(known<2||profiles.size()<=3)return;
  profiles.sort((a,b)->Double.compare(bias.getOrDefault(b.id,0.0),bias.getOrDefault(a.id,0.0)));
  int oldest=2;
  for(int i=3;i<profiles.size();i++)if(last.getOrDefault(profiles.get(i).id,0L)<last.getOrDefault(profiles.get(oldest).id,0L))oldest=i;
  Collections.swap(profiles,2,oldest);first=3;
 }
 static boolean enough(Collection<Net.Result> results){
  for(Net.Result r:results)if(r.error.isEmpty()&&r.ping>=0&&r.ping<600&&r.mbps>0&&r.loss<40)return true;
  return false;
 }
}
