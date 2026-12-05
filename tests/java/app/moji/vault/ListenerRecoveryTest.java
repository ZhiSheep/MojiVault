package app.moji.vault;

import android.app.job.JobInfo;
import android.content.Context;
import android.os.Handler;
import java.lang.reflect.Field;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public final class ListenerRecoveryTest {
    private static void expect(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void drain() throws Exception {
        Field field=ListenerRecovery.class.getDeclaredField("IO");field.setAccessible(true);
        ((ExecutorService)field.get(null)).submit(()->{}).get(5,TimeUnit.SECONDS);
    }
    public static void main(String[] args) throws Exception {
        Context c=new Context();InboxListener.allowed=true;InboxListener.connected=false;
        ListenerRecovery.checkNow(c);
        JobInfo watchdog=c.scheduler.getPendingJob(ListenerRecovery.WATCHDOG);
        expect(watchdog!=null&&watchdog.persisted&&watchdog.periodic==ListenerRecovery.PERIOD,"watchdog should survive reboot");
        expect(c.scheduler.getPendingJob(ListenerRecovery.RETRY_FIRST)!=null&&Handler.count()==1,"disconnect should schedule recovery and an in-process retry");
        int scheduled=c.scheduler.schedules;ListenerRecovery.checkNow(c);
        expect(c.scheduler.schedules==scheduled&&Handler.count()==1,"repeated checks must not duplicate pending work");
        Handler.fire();drain();
        expect(InboxListener.resets==1,"stale binding should be automatically reset after the grace period");
        expect(c.scheduler.getPendingJob(ListenerRecovery.RETRY_FIRST)==null&&c.scheduler.getPendingJob(ListenerRecovery.RETRY_FIRST+1)!=null,"local retry should advance the bounded job sequence");
        ListenerRecovery.checkNow(c);
        expect(Handler.count()==0,"disconnect callbacks must not restart rapid retries while a later attempt is pending");
        ListenerRecovery.jobNow(c,ListenerRecovery.RETRY_FIRST+1,()->true);
        c.scheduler.cancel(ListenerRecovery.RETRY_FIRST+1);
        expect(c.scheduler.getPendingJob(ListenerRecovery.RETRY_FIRST+2)!=null,"failed retry should back off");
        ListenerRecovery.jobNow(c,ListenerRecovery.RETRY_FIRST+2,()->true);
        c.scheduler.cancel(ListenerRecovery.RETRY_FIRST+2);
        expect(c.scheduler.pending.size()==1,"retry sequence must stop and leave only the watchdog");
        InboxListener.connected=true;ListenerRecovery.checkNow(c);
        int resets=InboxListener.resets;
        InboxListener.connected=false;ListenerRecovery.jobNow(c,ListenerRecovery.WATCHDOG,()->true);
        expect(c.scheduler.getPendingJob(ListenerRecovery.RETRY_FIRST)!=null,"watchdog should detect a lost process connection");
        InboxListener.connected=true;Handler.fire();drain();
        expect(InboxListener.resets==resets,"a listener that connected during the delay must never be unbound");
        ListenerRecovery.checkNow(c);
        expect(c.scheduler.pending.size()==1&&Handler.count()==0,"successful connection should cancel retries");
        InboxListener.connected=false;ListenerRecovery.checkNow(c);
        ListenerRecovery.jobNow(c,ListenerRecovery.RETRY_FIRST,()->false);
        expect(InboxListener.resets==resets,"a stopped Android job must not reset the listener");
        InboxListener.allowed=false;ListenerRecovery.checkNow(c);
        expect(c.scheduler.pending.isEmpty()&&Handler.count()==0,"revoking permission should cancel all recovery work");
        System.out.println("PASS: listener recovery, backoff, permissions and connection races");
        System.exit(0);
    }
}
