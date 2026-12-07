package app.moji.vault;

import android.view.MotionEvent;
import android.view.View;
import androidx.activity.ComponentActivity;

/** Keep Android back behavior while allowing an inward edge swipe on every app page. */
abstract class MojiActivity extends ComponentActivity {
    private boolean tracking,consumed,fromRight,canCommit,customPreview;
    private float startX,startY;
    private View movingContent;
    private PlatformBackPreview platformBack;

    // Screens with a retained previous page can provide a real, interactive back preview.
    protected boolean startBackPreview(boolean fromRight){return false;}
    protected void updateBackPreview(float progress){}
    protected void finishBackPreview(boolean commit){}
    // A screen that changes content in the same root should animate that content itself.
    protected boolean previewRootOnBack(){return true;}

    /** Installed by activities that explicitly opt in to system back progress. */
    protected final void installPlatformBackPreview(){
        if(platformBack==null){platformBack=new PlatformBackPreview(this);getOnBackPressedDispatcher().addCallback(this,platformBack);}
    }

    @Override protected void onResume(){super.onResume();InterruptedRestoreActivity.guard(this);ListenerRecovery.kick(this);}

    @Override protected void onPause(){
        if(platformBack!=null)platformBack.cancelPreview();
        if(customPreview)finishBackPreview(false);
        customPreview=false;tracking=false;consumed=false;canCommit=false;
        Motion.reset(movingContent);movingContent=null;Ui.finishPageTransition(this);
        super.onPause();
    }

    private float distance(MotionEvent event){float dx=event.getX()-startX;return fromRight?-dx:dx;}
    private float progress(float distance){
        float threshold=Ui.dp(this,32),width=getWindow().getDecorView().getWidth();
        return Math.min(1f,Math.max(0f,distance-threshold)/Math.max(1f,width-threshold));
    }
    private void preview(float distance){
        if(movingContent==null||!Motion.enabled())return;
        // Start at zero when the gesture is recognized; resistance avoids a hard stop.
        float travel=Math.max(0,distance-Ui.dp(this,32));
        float shift=Ui.dp(this,24)*(1f-(float)Math.exp(-travel/Math.max(1,Ui.dp(this,96))));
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
                movingContent=null;
            }
            else if(action==MotionEvent.ACTION_MOVE&&canCommit){
                if(customPreview)updateBackPreview(progress(distance(event)));
                else preview(distance(event));
            }
            else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                boolean back=action==MotionEvent.ACTION_UP&&canCommit&&distance(event)>Ui.dp(this,88)
                        &&distance(event)>Math.abs(event.getY()-startY)*2;
                View content=movingContent;consumed=false;movingContent=null;
                if(customPreview){if(action==MotionEvent.ACTION_UP)updateBackPreview(progress(distance(event)));customPreview=false;finishBackPreview(back);}
                else if(back){
                    if(platformBack!=null)platformBack.performBack();else onBackPressed();
                    if(isFinishing()){
                        // Continue in the direction of the finger when leaving an activity.
                        if(fromRight&&Motion.enabled())overridePendingTransition(R.anim.moji_close_enter_right,R.anim.moji_close_exit_left);
                    }else if(content==Ui.pageRoot(this)){
                        // A same-root change must not jump when the finger is released.
                        Motion.settle(content);
                    }
                }else Motion.settle(content);
            }
            return true;
        }
        else if(action==MotionEvent.ACTION_POINTER_DOWN){tracking=false;}
        else if(tracking&&action==MotionEvent.ACTION_MOVE){
            float dy=event.getY()-startY,travel=distance(event);
            if(Math.abs(dy)>Ui.dp(this,48)||travel< -Ui.dp(this,12))tracking=false;
            else if(travel>Ui.dp(this,32)&&travel>Math.abs(dy)*2){
                tracking=false;consumed=true;MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
                Ui.finishPageTransition(this);
                movingContent=GlassMenu.showing(this)||GlassCalendar.showing(this)||!previewRootOnBack()?null:Ui.pageRoot(this);
                customPreview=Motion.enabled()&&startBackPreview(fromRight);
                if(customPreview)updateBackPreview(progress(travel));
                else{if(movingContent!=null)movingContent.animate().cancel();preview(travel);}
                return true;
            }
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)tracking=false;
        return super.dispatchTouchEvent(event);
    }
}
