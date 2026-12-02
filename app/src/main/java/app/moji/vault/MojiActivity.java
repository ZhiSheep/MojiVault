package app.moji.vault;

import android.app.Activity;
import android.view.MotionEvent;

/** Keep Android back behavior while allowing an inward edge swipe on every app page. */
abstract class MojiActivity extends Activity {
    private boolean tracking,consumed,fromRight;
    private float startX,startY;
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            consumed=false;startX=event.getX();startY=event.getY();int width=getWindow().getDecorView().getWidth();
            fromRight=width>0&&startX>=width-Ui.dp(this,20);tracking=startX<=Ui.dp(this,20)||fromRight;
        }else if(consumed){if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)consumed=false;return true;}
        else if(action==MotionEvent.ACTION_POINTER_DOWN){tracking=false;}
        else if(tracking&&action==MotionEvent.ACTION_MOVE){
            float dx=event.getX()-startX,dy=event.getY()-startY,distance=fromRight?-dx:dx;
            if(Math.abs(dy)>Ui.dp(this,48)||distance< -Ui.dp(this,12))tracking=false;
            else if(distance>Ui.dp(this,88)&&distance>Math.abs(dy)*2){
                tracking=false;consumed=true;MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();onBackPressed();return true;
            }
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)tracking=false;
        return super.dispatchTouchEvent(event);
    }
}
