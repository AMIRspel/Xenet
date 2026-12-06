package app.xenet.client;

import android.app.job.JobParameters;
import android.app.job.JobService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Periodic JobService that refreshes overdue subscription links in the background. */
public final class SubAutoUpdateService extends JobService {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private volatile Future<?> running;

 @Override public boolean onStartJob(JobParameters params){
  running=worker.submit(()->{
   try{
    SubAutoUpdater.updateDueNow(SubAutoUpdateService.this,0);
   }finally{
    jobFinished(params,false);
   }
  });
  return true;
 }

 @Override public boolean onStopJob(JobParameters params){
  Future<?> f=running;
  if(f!=null)f.cancel(true);
  return true;
 }

 @Override public void onDestroy(){
  worker.shutdownNow();
  super.onDestroy();
 }
}
