package androidx.activity;
import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.Window;
public class ComponentActivity extends Context {
    private final Window window=new Window(this);private final ViewGroup content=new ViewGroup(this);private final OnBackPressedDispatcher dispatcher=new OnBackPressedDispatcher();private boolean finishing;
    public int enterAnimation,exitAnimation;
    public Window getWindow(){return window;} public ViewGroup testContent(){return content;}
    public OnBackPressedDispatcher getOnBackPressedDispatcher(){return dispatcher;}
    public boolean dispatchTouchEvent(MotionEvent event){return true;}
    public void onBackPressed(){dispatcher.onBackPressed(this);} public void finish(){finishing=true;} public boolean isFinishing(){return finishing;}
    public void overridePendingTransition(int enter,int exit){enterAnimation=enter;exitAnimation=exit;}
    protected void onPause(){}
    protected void onResume(){}
}
