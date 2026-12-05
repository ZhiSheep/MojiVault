package android.view;
import android.view.animation.Interpolator;
import java.util.ArrayDeque;
public final class ViewPropertyAnimator {
    private static final ArrayDeque<Runnable> pending=new ArrayDeque<>();
    private final View view;private int revision;
    private Float x,y,alpha,scaleX,scaleY;private Runnable end;
    ViewPropertyAnimator(View view){this.view=view;}
    public ViewPropertyAnimator translationX(float value){x=value;return this;}
    public ViewPropertyAnimator translationY(float value){y=value;return this;}
    public ViewPropertyAnimator alpha(float value){alpha=value;return this;}
    public ViewPropertyAnimator scaleX(float value){scaleX=value;return this;}
    public ViewPropertyAnimator scaleY(float value){scaleY=value;return this;}
    public ViewPropertyAnimator setDuration(long value){return this;}
    public ViewPropertyAnimator setInterpolator(Interpolator value){return this;}
    public ViewPropertyAnimator withEndAction(Runnable value){end=value;return this;}
    public void cancel(){revision++;x=y=alpha=scaleX=scaleY=null;end=null;}
    public void start(){
        int ticket=revision;Float px=x,py=y,pa=alpha,psx=scaleX,psy=scaleY;Runnable callback=end;
        x=y=alpha=scaleX=scaleY=null;end=null;
        pending.add(()->{if(ticket!=revision)return;
            if(px!=null)view.setTranslationX(px);if(py!=null)view.setTranslationY(py);if(pa!=null)view.setAlpha(pa);
            if(psx!=null)view.setScaleX(psx);if(psy!=null)view.setScaleY(psy);if(callback!=null)callback.run();});
    }
    public static void finishAll(){while(!pending.isEmpty())pending.remove().run();}
}
