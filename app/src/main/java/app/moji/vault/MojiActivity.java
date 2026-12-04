package app.moji.vault;

import android.view.MotionEvent;
import android.view.View;
import androidx.activity.ComponentActivity;

/** Keep Android back behavior while allowing an inward edge swipe on every app page. */
abstract class MojiActivity extends ComponentActivity {
    private boolean tracking,consumed,fromRight,canCommit,customPreview;
    private float startX,startY;
    private View movingContent;

    // Screens with a retained previous page can provide a real, interactive back preview.
    protected boolean startBackPreview(boolean fromRight){return false;}
    protected void updateBackPreview(float progress){}
    protected void finishBackPreview(boolean commit){}

    private float distance(MotionEvent event){float dx=event.getX()-startX;return fromRight?-dx:dx;}
    private void preview(float distance){
        if(movingContent==null||!Motion.enabled())return;
        float shift=Math.min(Ui.dp(this,24),Math.max(0,distance)*.22f);
        movingContent.setTranslationX(fromRight?-shift:shift);
        movingContent.setAlpha(1f-Math.min(.035f,shift/Math.max(1,Ui.dp(this,24))*.035f));
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            consumed=false;customPreview=false;startX=event.getX();startY=event.getY();int width=getWindow().getDecorView().getWidth();
            fromRight=width>0&&startX>=width-Ui.dp(this,20);tracking=startX<=Ui.dp(this,20)||fromRight;movingContent=null;canCommit=true;
        }else if(consumed){
            if(action==MotionEvent.ACTION_POINTER_DOWN){
                canCommit=false;
                if(customPreview){finishBackPreview(false);customPreview=false;}else Motion.settle(movingContent);
            }
            else if(action==MotionEvent.ACTION_MOVE&&canCommit){
                if(customPreview)updateBackPreview(Math.min(1f,Math.max(0f,distance(event))/Math.max(1,getWindow().getDecorView().getWidth())));
                else preview(distance(event));
            }
            else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                boolean back=action==MotionEvent.ACTION_UP&&canCommit&&distance(event)>Ui.dp(this,88)
                        &&distance(event)>Math.abs(event.getY()-startY)*2;
                View content=movingContent;consumed=false;movingContent=null;
                if(customPreview){customPreview=false;finishBackPreview(back);}
                else{if(back)onBackPressed();Motion.settle(content);}
            }
            return true;
        }
        else if(action==MotionEvent.ACTION_POINTER_DOWN){tracking=false;}
        else if(tracking&&action==MotionEvent.ACTION_MOVE){
            float dy=event.getY()-startY,travel=distance(event);
            if(Math.abs(dy)>Ui.dp(this,48)||travel< -Ui.dp(this,12))tracking=false;
            else if(travel>Ui.dp(this,32)&&travel>Math.abs(dy)*2){
                tracking=false;consumed=true;MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();movingContent=findViewById(android.R.id.content);
                customPreview=Motion.enabled()&&startBackPreview(fromRight);
                if(customPreview)updateBackPreview(Math.min(1f,travel/Math.max(1,getWindow().getDecorView().getWidth())));
                else{if(movingContent!=null)movingContent.animate().cancel();preview(travel);}
                return true;
            }
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)tracking=false;
        return super.dispatchTouchEvent(event);
    }
}
