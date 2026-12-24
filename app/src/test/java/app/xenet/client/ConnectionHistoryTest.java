package app.xenet.client;

import org.junit.Test;
import static org.junit.Assert.*;
import org.json.*;
import java.util.*;

public class ConnectionHistoryTest {
 final long now=System.currentTimeMillis();
 final List<Profile> profiles=new ArrayList<>();
 final JSONObject d=new JSONObject();
 public ConnectionHistoryTest()throws Exception{
  d.put("profiles",new JSONArray()).put("selected","");
  for(int n=0;n<6;n++)profiles.add(new Profile("p"+n,"","server","host",443,"vless","[{\"secret\":\"password"+n+"\"}]"));
  Store.append(d,profiles);
 }
 void event(int n,String network,String kind,long age)throws Exception{
  ConnectionHistory.append(d,network,ConnectionHistory.server(profiles.get(n)),kind,900,null);
  JSONArray h=d.getJSONArray("history");h.getJSONObject(h.length()-1).put("at",now-age);
 }
 ConnectionHistory plan(String network){return new ConnectionHistory(new ArrayList<>(profiles),d,network,false,now);}
 @Test public void isolationAndAge()throws Exception{
  event(0,"mobile","drop",0);event(0,"wifi","session",0);
  event(1,"wifi","failure",ConnectionHistory.DAY*6);
  event(2,"wifi","failure",ConnectionHistory.DAY*7);
  event(3,"wifi","failure",0);
  assertTrue(plan("mobile").bias.get("p0")<0);
  assertTrue(plan("wifi").bias.get("p0")>0);
  assertTrue(plan("wifi").bias.get("p3")<plan("wifi").bias.get("p1"));
  assertFalse(plan("wifi").bias.containsKey("p2"));
  assertTrue(plan("").bias.isEmpty());
  assertFalse(d.getJSONArray("history").toString().contains("password"));
  assertEquals(6,plan("other").first);
  assertTrue(new ConnectionHistory(new ArrayList<>(profiles),d,"shared",true,now).bias.containsKey("p1"));
 }
 @Test public void shortlistAndFallback()throws Exception{
  event(4,"wifi","session",10);event(5,"wifi","session",20);
  ArrayList<Profile> rows=new ArrayList<>(profiles);
  assertEquals(3,new ConnectionHistory(rows,d,"wifi",false,now).first);
  assertEquals("p4",rows.get(0).id);assertEquals("p5",rows.get(1).id);assertEquals("p0",rows.get(2).id);
  assertFalse(ConnectionHistory.enough(Collections.singleton(new Net.Result("x",-1,0,-1,"TIMEOUT"))));
  Net.Result r=new Net.Result("x",110,100,10,"");
  r.loss=60;assertFalse(ConnectionHistory.enough(Collections.singleton(r)));
  r.loss=0;assertTrue(ConnectionHistory.enough(Collections.singleton(r)));
 }
 @Test public void expiryRemovalAndSettings()throws Exception{
  assertFalse(ConnectionOptions.defaults().disableLearning);
  assertFalse(ConnectionOptions.defaults().sharedHistory);
  event(0,"wifi","session",0);event(1,"wifi","session",7*ConnectionHistory.DAY);
  ConnectionHistory.prune(d,now);assertEquals(1,d.getJSONArray("history").length());
  d.getJSONArray("profiles").remove(0);ConnectionHistory.prune(d,now);assertFalse(d.has("history"));
  d.put("options",Parser.obj("disableLearning",true));
  ConnectionHistory.append(d,"wifi","p","session",1,null);assertFalse(d.has("history"));
 }
}
