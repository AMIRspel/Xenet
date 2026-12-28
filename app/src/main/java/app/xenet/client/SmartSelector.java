package app.xenet.client;

import java.util.*;
import java.util.concurrent.*;

/** Two-stage selection. History only schedules probes, never substitutes for live evidence. */
final class SmartSelector {
 static final String DAILY="daily", SPEED="speed";
 interface Probe { Sample run(Profile p,boolean full)throws Exception; }
 interface Progress { void update(int done,int total); }

 static final class Sample {
  final Profile profile;
  Net.Result result;
  long loaded;
  int failures;
  Sample(Profile p,Net.Result r){profile=p;result=r;}
  boolean valid(){return result.error.isEmpty()&&result.ping>0;}
  double score(boolean speed){
   if(!valid())return 0;
   double ping=result.ping,load=Math.max(0,loaded-result.ping);
   double stability=1/(1+failures*.45);
   if(loaded<0){
    // If the request did not finish, the body duration is only a lower bound.
    double window=result.mbps>0?result.bytes*.008/result.mbps:0;
    load=Math.max(0,window-ping);
    stability*=.8;
   }
   if(speed){
    if(result.mbps<=0)return stability/(1+ping/200);
    return result.mbps*stability/(1+ping/3000+load/4000);
   }
   double bandwidth=result.mbps>0?.28+.72*Math.min(1,Math.log1p(result.mbps)/Math.log(13)):.58;
   return bandwidth*stability/(1+ping/180+load/220);
  }
  void combine(Sample next){
   if(!next.valid()){failures++;return;}
   double a=result.mbps,b=next.result.mbps;
   double rate=a>0&&b>0?2/(1/a+1/b):Math.max(a,b);
   if((a>0)!=(b>0))failures++;
   failures+=next.failures;
   loaded=Math.max(loaded,next.loaded);
   result=new Net.Result(profile.id,EngineService.REAL,(result.ping+next.result.ping)/2,
    b>0?next.result.bytes:result.bytes,rate,"",next.result.testedAt);
  }
 }

 private final boolean speed;
 private final Map<String,Double> history;
 private final String active;
 SmartSelector(boolean speed,Map<String,Double> history,String active){
  this.speed=speed;this.history=history;this.active=active;
 }
 private double prior(Profile p){return history.getOrDefault(p.id,0.0);}
 private List<Profile> order(List<Profile> profiles){
  List<Profile> sorted=new ArrayList<>(profiles);
  Collections.shuffle(sorted);
  sorted.sort((a,b)->Double.compare(prior(b),prior(a)));
  Set<String> hosts=new HashSet<>();
  List<Profile> queue=new ArrayList<>(),rest=new ArrayList<>();
  for(Profile p:sorted){
   if(p.id.equals(active))queue.add(0,p);
   else if(hosts.add(p.host.toLowerCase(Locale.ROOT)))queue.add(p);
   else rest.add(p);
  }
  queue.addAll(rest);
  return queue;
 }
 private boolean enough(List<Sample> live,int checked){
  if(live.isEmpty())return false;
  boolean clear=live.size()>=3 && live.get(0).result.ping<300 &&
   live.get(1).result.ping>live.get(0).result.ping*13/10;
  if(speed){
   live.sort(this::compare);
   clear=live.size()>=3&&live.get(0).result.mbps>0&&live.get(0).score(true)>1.3*live.get(1).score(true);
  }
  int budget=speed?20:12;
  return checked>=budget||clear&&(prior(live.get(0).profile)>0||checked>=(speed?12:8));
 }
 private List<Sample> finalists(List<Sample> live){
  List<Sample> chosen=new ArrayList<>(live.subList(0,Math.min(2,live.size())));
  if(live.size()>2){
   Sample extra=live.get(2);
   for(Sample s:live.subList(2,live.size())){
    if(s.profile.id.equals(active)){extra=s;break;}
    if(prior(s.profile)>prior(extra.profile))extra=s;
   }
   chosen.add(extra);
  }
  return chosen;
 }
 private int compare(Sample a,Sample b){
  if(speed&&(a.result.mbps>0)!=(b.result.mbps>0))return a.result.mbps>0?-1:1;
  return Double.compare(b.score(speed),a.score(speed));
 }
 private boolean close(Sample a,Sample b){
  return (!speed||(a.result.mbps>0)==(b.result.mbps>0))&&b.score(speed)>=.90*a.score(speed);
 }
 List<Sample> rank(List<Profile> profiles,Tasks.Job job,ExecutorService pool,Probe probe,Progress progress)throws Exception{
  List<Profile> queue=order(profiles);
  List<Sample> live=new ArrayList<>();
  int checked=0;
  while(checked<queue.size()){
   job.check();
   int n=Math.min(4,queue.size()-checked);
   List<Future<Sample>> wave=new ArrayList<>();
   for(int i=0;i<n;i++){
    Profile p=queue.get(checked+i);
    final int delay=i*60;
    wave.add(pool.submit(()->{Thread.sleep(delay);job.check();return probe.run(p,false);}));
   }
   for(Future<Sample> f:wave){
    job.check();
    Sample s=f.get();
    if(s.valid())live.add(s);
    progress.update(++checked,queue.size());
   }
   live.sort(Comparator.comparingLong(s->s.result.ping));
   if(enough(live,checked))break;
  }
  List<Sample> chosen=finalists(live);
  List<Sample> ranked=new ArrayList<>();
  for(int i=0;i<chosen.size();i++){
   job.check();
   Sample s=probe.run(chosen.get(i).profile,true);
   if(s.valid())ranked.add(s);
   progress.update(i+1,chosen.size());
  }
  ranked.sort(this::compare);
  if(ranked.size()>1&&close(ranked.get(0),ranked.get(1))){
   for(int i=1;i>=0;i--){
    job.check();
    Sample s=ranked.get(i);
    s.combine(probe.run(s.profile,true));
   }
   ranked.sort(this::compare);
  }
  for(int i=0;i<ranked.size();i++){
   Sample s=ranked.get(i);
   if(s.profile.id.equals(active)&&close(ranked.get(0),s)){Collections.swap(ranked,0,i);break;}
  }
  for(Sample s:live)if(!chosen.contains(s))ranked.add(s);
  return ranked;
 }
}
