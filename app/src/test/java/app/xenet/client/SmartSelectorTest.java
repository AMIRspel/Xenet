package app.xenet.client;

import org.junit.*;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class SmartSelectorTest {
 private final ExecutorService pool=Executors.newFixedThreadPool(4);
 private final Tasks tasks=new Tasks(Runnable::run);
 private final Tasks.Job job=tasks.begin("smart");
 @After public void close(){tasks.stop();pool.shutdownNow();}

 private SmartSelector.Sample point(String id,long idle,long load,double rate){
  Profile p=new Profile(id,"g",id,id,443,"vless","[]");
  SmartSelector.Sample s=new SmartSelector.Sample(p,
   new Net.Result(id,"real",idle,0,rate,idle<0?"TIMEOUT":"",1L));
  s.loaded=load;
  return s;
 }
 private List<SmartSelector.Sample> choose(boolean speed,String current,SmartSelector.Sample... paths)throws Exception{
  List<Profile> group=new ArrayList<>();
  Map<String,SmartSelector.Sample> samples=new HashMap<>();
  for(SmartSelector.Sample s:paths){group.add(s.profile);samples.put(s.profile.id,s);}
  SmartSelector selector=new SmartSelector(speed,Collections.singletonMap("dead",100.0),current);
  return selector.rank(group,job,pool,(p,full)->samples.get(p.id),(i,n)->{});
 }
 @Test public void twoModesDisagreeOnCongestedServer()throws Exception{
  for(boolean speed:new boolean[]{false,true}){
   List<SmartSelector.Sample> ranked=choose(speed,"",point("fast",18,560,39),
    point("responsive",32,50,12),point("dead",-1,0,-1),point("filtered",90,0,-1));
   assertEquals(3,ranked.size());
   assertEquals(speed?"fast":"responsive",ranked.get(0).profile.id);
  }
 }
 @Test public void holdHealthyTunnelOnlyInsideTolerance()throws Exception{
  assertEquals("a",choose(true,"a",point("a",30,51,25),point("b",30,51,26)).get(0).profile.id);
  assertEquals("b",choose(true,"a",point("a",30,51,25),point("b",30,51,60)).get(0).profile.id);
  assertEquals("b",choose(true,"a",point("a",30,0,-1),point("b",30,40,.05)).get(0).profile.id);
 }
 @Test public void pingOnlyCanBeatSlowDownload()throws Exception{
  assertEquals("filtered",choose(false,"",point("slow",800,1200,.2),point("filtered",47,0,-1)).get(0).profile.id);
  assertTrue(choose(false,"",point("dead",-1,0,-1)).isEmpty());
 }
 @Test public void historyChangesAdmissionButMustBeRechecked()throws Exception{
  List<Profile> profiles=new ArrayList<>();
  for(int i=0;i<32;i++)profiles.add(point(""+i,20,20,1).profile);
  Map<String,Double> history=Collections.singletonMap("31",10.0);
  AtomicInteger checked=new AtomicInteger(),fullCount=new AtomicInteger();
  List<SmartSelector.Sample> ranked=new SmartSelector(false,history,"").rank(profiles,job,pool,(p,full)->{
   if(full)fullCount.incrementAndGet();else checked.incrementAndGet();
   return point(p.id,p.id.equals("31")?10:50,70,p.id.equals("31")?.1:9);
  },(n,count)->{});
  assertEquals(4,checked.get());
  assertTrue(fullCount.get()<=5);
  assertNotEquals("31",ranked.get(0).profile.id);
 }
 @Test public void cancellationSkipsDownloads()throws Exception{
  tasks.stop();
  try{choose(false,"",point("a",15,40,9));fail("ignored stop");}catch(InterruptedException expected){}
 }
}
