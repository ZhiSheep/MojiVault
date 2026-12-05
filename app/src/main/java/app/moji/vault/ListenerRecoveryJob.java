package app.moji.vault;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs brief checks off the main thread and respects jobs stopped by Android. */
public final class ListenerRecoveryJob extends JobService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ConcurrentHashMap<Integer,AtomicBoolean> running=new ConcurrentHashMap<>();

    @Override public boolean onStartJob(JobParameters params){
        int id=params.getJobId();AtomicBoolean active=new AtomicBoolean(true);
        AtomicBoolean previous=running.put(id,active);if(previous!=null)previous.set(false);
        ListenerRecovery.runJob(this,id,active::get,()->main.post(()->{
            if(running.remove(id,active)&&active.get())jobFinished(params,false);
        }));
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        AtomicBoolean active=running.remove(params.getJobId());if(active!=null)active.set(false);
        return false; // The next periodic check can start a fresh bounded recovery.
    }
    @Override public void onDestroy(){
        for(AtomicBoolean active:running.values())active.set(false);
        running.clear();super.onDestroy();
    }
}
