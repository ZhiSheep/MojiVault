package android.view;
import android.content.Context;
public class View {
    public static final int IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS=4;
    public interface OnTouchListener { boolean onTouch(View view,MotionEvent event); }
    private final Context context;private final ViewPropertyAnimator animator=new ViewPropertyAnimator(this);
    private final ViewTreeObserver observer=new ViewTreeObserver();
    private float translationX,translationY,alpha=1f,scaleX=1f,scaleY=1f;
    private int width=400,height=400,importance;private boolean clickable;ViewGroup parent;
    public View(Context context){this.context=context;}
    public Context getContext(){return context;}
    public ViewPropertyAnimator animate(){return animator;}
    public ViewTreeObserver getViewTreeObserver(){return observer;}
    public float getTranslationX(){return translationX;} public void setTranslationX(float value){translationX=value;}
    public float getTranslationY(){return translationY;} public void setTranslationY(float value){translationY=value;}
    public float getAlpha(){return alpha;} public void setAlpha(float value){alpha=value;}
    public float getScaleX(){return scaleX;} public void setScaleX(float value){scaleX=value;}
    public float getScaleY(){return scaleY;} public void setScaleY(float value){scaleY=value;}
    public boolean isClickable(){return clickable;} public void setClickable(boolean value){clickable=value;}
    public void setImportantForAccessibility(int value){importance=value;} public int getImportantForAccessibility(){return importance;}
    public int getWidth(){return width;} public void setWidth(int value){width=value;}
    public int getHeight(){return height;} public void setHeight(int value){height=value;}
    public Object getParent(){return parent;}
    public void setOnTouchListener(OnTouchListener listener){}
}
