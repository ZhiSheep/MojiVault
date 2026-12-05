package android.app.job;
import android.content.ComponentName;
public final class JobInfo {
    public final int id;public long periodic,latency;public boolean persisted;
    private JobInfo(int id){this.id=id;}
    public static final class Builder {
        private final JobInfo info;
        public Builder(int id,ComponentName name){info=new JobInfo(id);}
        public Builder setPeriodic(long value){info.periodic=value;return this;}
        public Builder setMinimumLatency(long value){info.latency=value;return this;}
        public Builder setPersisted(boolean value){info.persisted=value;return this;}
        public JobInfo build(){return info;}
    }
}
