package app.moji.vault;

import android.app.Application;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/** Bounded recovery for an authorized notification listener, without a foreground service. */
final class ListenerRecovery {
    static final int WATCHDOG=0x4d10, RETRY_FIRST=0x4d11;
    static final long PERIOD=30*60_000L;
    static final long[] DELAYS={15_000L,60_000L,300_000L};
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    // Only the recovery executor touches these fields.
    private static Runnable localRetry;
    private static int localGeneration;
    private static boolean localAttempted;

    private ListenerRecovery(){}

    static void kick(Context context){
        // The isolated WebView process has its own static connection state.
        if(!context.getPackageName().equals(Application.getProcessName()))return;
        Context app=context.getApplicationContext();
        IO.execute(()->safely(()->checkNow(app)));
    }

    static void connected(Context context){
        Context app=context.getApplicationContext();
        IO.execute(()->safely(()->{localAttempted=false;checkNow(app);}));
    }

    static void runJob(Context context,int id,BooleanSupplier active,Runnable finished){
        Context app=context.getApplicationContext();
        IO.execute(()->{
            try{safely(()->{if(active.getAsBoolean())jobNow(app,id,active);});}
            finally{finished.run();}
        });
    }

    private static void safely(Runnable action){
        try{action.run();}catch(RuntimeException unavailable){Log.w("ListenerRecovery","Recovery check failed",unavailable);}
    }
    private static JobScheduler scheduler(Context c){return c.getSystemService(JobScheduler.class);}
    private static ComponentName service(Context c){return new ComponentName(c,ListenerRecoveryJob.class);}

    static void checkNow(Context c){
        JobScheduler jobs=scheduler(c);
        if(!InboxListener.authorized(c)){cancelAll(jobs);cancelLocal();localAttempted=false;return;}
        ensureWatchdog(c,jobs);
        if(InboxListener.connected){cancelRetries(jobs);cancelLocal();localAttempted=false;return;}
        InboxListener.reconnect(c);
        if(scheduleFirst(c,jobs))scheduleLocal(c);
    }
    static void jobNow(Context c,int id,BooleanSupplier active){
        JobScheduler jobs=scheduler(c);
        if(!InboxListener.authorized(c)){cancelAll(jobs);cancelLocal();localAttempted=false;return;}
        ensureWatchdog(c,jobs);
        if(InboxListener.connected){cancelRetries(jobs);cancelLocal();localAttempted=false;return;}
        if(id==WATCHDOG){
            localAttempted=false;
            InboxListener.reconnect(c);if(scheduleFirst(c,jobs))scheduleLocal(c);return;
        }
        int step=id-RETRY_FIRST;
        if(step<0||step>=DELAYS.length)return;
        if(step==0){cancelLocal();localAttempted=true;}
        if(active.getAsBoolean())retry(c,jobs,step,active);
    }
    private static void retry(Context c,JobScheduler jobs,int step,BooleanSupplier active){
        if(!active.getAsBoolean()||!InboxListener.authorized(c)||InboxListener.connected)return;
        // Android 14+ can clear a stale binding; older versions use requestRebind only.
        InboxListener.reconnectAutomatically(c);
        if(active.getAsBoolean()&&!InboxListener.connected&&InboxListener.authorized(c)&&step+1<DELAYS.length)
            schedule(c,jobs,step+1);
    }
    private static void ensureWatchdog(Context c,JobScheduler jobs){
        if(jobs==null)return;
        try{
            if(jobs.getPendingJob(WATCHDOG)==null)
                jobs.schedule(new JobInfo.Builder(WATCHDOG,service(c)).setPeriodic(PERIOD).setPersisted(true).build());
        }catch(RuntimeException unavailable){Log.w("ListenerRecovery","Cannot schedule background check",unavailable);}
    }
    private static boolean scheduleFirst(Context c,JobScheduler jobs){
        if(jobs==null)return true;
        try{
            for(int i=1;i<DELAYS.length;i++)if(jobs.getPendingJob(RETRY_FIRST+i)!=null)return false;
            if(jobs.getPendingJob(RETRY_FIRST)!=null)return true;
            schedule(c,jobs,0);
            return true;
        }catch(RuntimeException unavailable){Log.w("ListenerRecovery","Cannot inspect recovery jobs",unavailable);}
        return true;
    }
    private static void schedule(Context c,JobScheduler jobs,int step){
        if(jobs==null)return;
        try{
            int id=RETRY_FIRST+step;
            if(jobs.getPendingJob(id)==null)
                jobs.schedule(new JobInfo.Builder(id,service(c)).setMinimumLatency(DELAYS[step]).build());
        }catch(RuntimeException unavailable){Log.w("ListenerRecovery","Cannot schedule recovery",unavailable);}
    }
    private static void scheduleLocal(Context c){
        if(localRetry!=null||localAttempted)return;
        final int generation=++localGeneration;
        localRetry=()->IO.execute(()->safely(()->{
            if(generation!=localGeneration)return;
            localRetry=null;localAttempted=true;
            JobScheduler jobs=scheduler(c);
            if(jobs!=null)jobs.cancel(RETRY_FIRST);
            retry(c,jobs,0,()->true);
        }));
        MAIN.postDelayed(localRetry,DELAYS[0]);
    }
    private static void cancelLocal(){
        localGeneration++;
        if(localRetry!=null){MAIN.removeCallbacks(localRetry);localRetry=null;}
    }
    private static void cancelRetries(JobScheduler jobs){
        if(jobs!=null)for(int i=0;i<DELAYS.length;i++)jobs.cancel(RETRY_FIRST+i);
    }
    private static void cancelAll(JobScheduler jobs){
        if(jobs!=null){jobs.cancel(WATCHDOG);cancelRetries(jobs);}
    }
}
