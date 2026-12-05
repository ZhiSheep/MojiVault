package android.view;
public final class MotionEvent {
    public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
    private int action;private final float x,y;
    public MotionEvent(int action,float x,float y){this.action=action;this.x=x;this.y=y;}
    public static MotionEvent obtain(MotionEvent other){return new MotionEvent(other.action,other.x,other.y);}
    public int getActionMasked(){return action;}
    public float getX(){return x;}
    public float getY(){return y;}
    public void setAction(int value){action=value;}
    public void recycle(){}
}
