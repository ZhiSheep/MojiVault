package android.view;
import java.util.ArrayList;
import java.util.List;
public final class ViewTreeObserver {
    public interface OnPreDrawListener { boolean onPreDraw(); }
    private final List<OnPreDrawListener> listeners=new ArrayList<>();
    public boolean isAlive(){return true;}
    public void addOnPreDrawListener(OnPreDrawListener listener){listeners.add(listener);}
    public void removeOnPreDrawListener(OnPreDrawListener listener){listeners.remove(listener);}
    public void dispatchPreDraw(){for(OnPreDrawListener listener:new ArrayList<>(listeners))listener.onPreDraw();}
    public int listenerCount(){return listeners.size();}
}
