package android.os;
import java.util.ArrayList;
import java.util.List;
public final class Handler {
    private static final List<Runnable> delayed=new ArrayList<>();
    public Handler(Looper looper){}
    public synchronized boolean postDelayed(Runnable task,long delay){synchronized(delayed){delayed.add(task);}return true;}
    public synchronized void removeCallbacks(Runnable task){synchronized(delayed){delayed.remove(task);}}
    public static int count(){synchronized(delayed){return delayed.size();}}
    public static void fire(){List<Runnable> tasks;synchronized(delayed){tasks=new ArrayList<>(delayed);delayed.clear();}for(Runnable task:tasks)task.run();}
}
