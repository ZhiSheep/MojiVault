package android.app.job;
import java.util.HashMap;
import java.util.Map;
public final class JobScheduler {
    public final Map<Integer,JobInfo> pending=new HashMap<>();public int schedules;
    public JobInfo getPendingJob(int id){return pending.get(id);}
    public int schedule(JobInfo job){schedules++;pending.put(job.id,job);return 1;}
    public void cancel(int id){pending.remove(id);}
}
