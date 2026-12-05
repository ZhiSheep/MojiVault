package android.content;
import android.app.job.JobScheduler;
public class Context {
    public final JobScheduler scheduler=new JobScheduler();
    public Context getApplicationContext(){return this;}
    public String getPackageName(){return "app.moji.vault";}
    public <T> T getSystemService(Class<T> type){return type.cast(scheduler);}
}
