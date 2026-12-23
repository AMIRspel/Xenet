package app.xenet.client;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Schedules and runs periodic background & foreground auto-updates for subscription groups. */
public final class SubAutoUpdater {
 public static final int JOB_ID=4208;
 private static final String PREF="xenet-sub-auto",KEY_HOURS="scheduled_hours";
 private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
 private static final AtomicBoolean RUNNING=new AtomicBoolean(false);

 public interface Callback { void done(int updatedGroups); }

 private SubAutoUpdater(){}

 public static boolean isDue(long updatedMs,int intervalHours,long nowMs){
  if(intervalHours<=0)return false;
  long intervalMs=intervalHours*3600_000L;
  return updatedMs<=0||(nowMs-updatedMs)>=intervalMs;
 }

 // Compare inside the transaction so a slow refresh cannot undo a deletion or edit.
 static boolean stillCurrent(JSONArray groups,JSONObject expected){
  String id=expected.optString("id");
  if(id.isEmpty())return false;
  for(int i=0;i<groups.length();i++){
   JSONObject current=groups.optJSONObject(i);
   if(current!=null&&id.equals(current.optString("id"))){
    return expected.optString("url").equals(current.optString("url"))
     &&expected.optString("name").equals(current.optString("name"))
     &&expected.optLong("updated")==current.optLong("updated");
   }
  }
  return false;
 }

 public static String label(int hours){
  if(hours<=0)return "Off";
  return hours==1?"Every 1 hour":"Every "+hours+" hours";
 }

 public static String badge(int hours){
  return hours<=0?"OFF":(hours+"h");
 }

 public static void syncSchedule(Context context,int hours){
  if(context==null)return;
  Context app=context.getApplicationContext();
  JobScheduler js=(JobScheduler)app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
  if(js==null)return;
  if(hours<=0){
   try{js.cancel(JOB_ID);}catch(Exception ignored){}
   app.getSharedPreferences(PREF,0).edit().putInt(KEY_HOURS,0).apply();
   return;
  }
  int prev=app.getSharedPreferences(PREF,0).getInt(KEY_HOURS,-1);
  boolean exists=false;
  try{
   for(JobInfo info:js.getAllPendingJobs()){
    if(info.getId()==JOB_ID){exists=true;break;}
   }
  }catch(Exception ignored){}
  if(exists&&prev==hours)return;
  try{
   JobInfo.Builder b=new JobInfo.Builder(JOB_ID,new ComponentName(app,SubAutoUpdateService.class))
    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    .setPeriodic(hours*3600_000L);
   try{b.setPersisted(true);}catch(Exception ignored){}
   if(js.schedule(b.build())==JobScheduler.RESULT_SUCCESS){
    app.getSharedPreferences(PREF,0).edit().putInt(KEY_HOURS,hours).apply();
   }
  }catch(Exception ignored){}
 }

 /** Runs synchronously on a background thread; updates all overdue subscription groups. */
 public static int updateDueNow(Context context,int proxyPort){
  if(context==null||!RUNNING.compareAndSet(false,true))return 0;
  Context app=context.getApplicationContext();
  int updatedCount=0;
  try{
   Store store=new Store(app);
   JSONObject data=store.transaction(null);
   ConnectionOptions opts=new ConnectionOptions(data.optJSONObject("options"));
   if(opts.subAutoUpdateHours<=0)return 0;
   JSONArray groups=data.optJSONArray("groups");
   if(groups==null||groups.length()==0)return 0;
   long now=System.currentTimeMillis();
   List<JSONObject> due=new ArrayList<>();
   for(int i=0;i<groups.length();i++){
    JSONObject g=groups.optJSONObject(i);
    if(g==null)continue;
    String url=g.optString("url","").trim();
    if(url.isEmpty())continue;
    if(isDue(g.optLong("updated",0),opts.subAutoUpdateHours,now))due.add(g);
   }
   for(JSONObject g:due){
    if(Thread.currentThread().isInterrupted())break;
    String id=g.optString("id","");
    String name=g.optString("name","Subscription");
    String url=g.optString("url","").trim();
    if(id.isEmpty()||url.isEmpty())continue;
    try{
     final SubMeta[] metaRef=new SubMeta[1];
     SubscriptionOperation.execute(id,url,proxyPort,(u,p)->{Net.SubPayload pay=Net.subscriptionPayload(u,p);metaRef[0]=pay.meta;return pay.body;},incoming->store.transaction(x->{
      if(!stillCurrent(x.getJSONArray("groups"),g))throw new IllegalStateException("SUBSCRIPTION_CHANGED");
      Store.replaceGroup(x,id,name,url,incoming);
      JSONArray gs=x.getJSONArray("groups");
      for(int k=0;k<gs.length();k++){
       if(id.equals(gs.getJSONObject(k).optString("id"))){
        JSONObject grp=gs.getJSONObject(k);
        grp.put("updated",System.currentTimeMillis());
        if(metaRef[0]!=null)metaRef[0].writeTo(grp);
       }
      }
     }));
     updatedCount++;
    }catch(Exception ignored){
     // Keep going to other subscriptions if one fails transiently.
    }
   }
  }catch(Exception ignored){
  }finally{
   RUNNING.set(false);
  }
  return updatedCount;
 }

 public static void checkDueAsync(Context context,int proxyPort,Callback callback){
  if(context==null||RUNNING.get()||SubscriptionJob.running())return;
  Context app=context.getApplicationContext();
  WORKER.execute(()->{
   int n=updateDueNow(app,proxyPort);
   if(callback!=null)new Handler(Looper.getMainLooper()).post(()->callback.done(n));
  });
 }
}
