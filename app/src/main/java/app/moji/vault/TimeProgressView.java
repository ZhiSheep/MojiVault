package app.moji.vault;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

/** Lightweight countdown decoration. The caller supplies the real elapsed fraction. */
final class TimeProgressView extends View {
    static final int PROGRESS=1, BLOCKS=2;
    private static final int BLOCK_COUNT=12;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect visibleRect=new Rect();
    private final int mode, foreground, track, quiet;
    private float shown=Float.NaN,target=Float.NaN,step;
    private int spoken=-1;
    private ValueAnimator movement;

    TimeProgressView(Context context,int mode){
        super(context);
        if(mode!=PROGRESS&&mode!=BLOCKS)throw new IllegalArgumentException("unknown time display");
        this.mode=mode;foreground=Ui.apple(context)?Ui.accent(context):Ui.fg(context);track=Ui.raised(context);
        quiet=Ui.mix(Ui.surface(context),foreground,.13f);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private float dp(float n){return n*getResources().getDisplayMetrics().density;}

    /** NaN means the record has no trustworthy start time; no progress is shown. */
    void setProgress(float elapsed,boolean animate){
        if(Float.isNaN(elapsed)||Float.isInfinite(elapsed)){
            cancelMotion();shown=target=Float.NaN;setVisibility(GONE);setContentDescription(null);return;
        }
        elapsed=Math.max(0f,Math.min(1f,elapsed));
        if(getVisibility()!=VISIBLE)setVisibility(VISIBLE);
        int percent=Math.round(elapsed*100f);
        if(percent!=spoken){spoken=percent;setContentDescription("时间进度，已过 "+percent+"%");}
        if(Float.isNaN(target)){shown=target=elapsed;invalidate();return;}
        if(Math.abs(elapsed-target)<0.0000001f)return;
        float from=shown;target=elapsed;
        boolean visible=isShown()&&getGlobalVisibleRect(visibleRect);
        boolean changedEnough=Math.abs(elapsed-from)*Math.max(1,getWidth())>=dp(.75f)
                ||(mode==BLOCKS&&(int)(from*BLOCK_COUNT)!=(int)(elapsed*BLOCK_COUNT));
        cancelMotion();
        if(!animate||!visible||!Motion.enabled()||!changedEnough){shown=target;invalidate();return;}
        final float start=from,end=elapsed;ValueAnimator animator=ValueAnimator.ofFloat(0f,1f);movement=animator;
        animator.setDuration(420);animator.setInterpolator(Motion.EASE_OUT);
        animator.addUpdateListener(a->{step=(float)a.getAnimatedValue();shown=start+(end-start)*step;invalidate();});
        animator.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator a){
            if(movement==a){movement=null;shown=target;step=0;invalidate();}
        }});animator.start();
    }

    private void cancelMotion(){if(movement!=null){ValueAnimator old=movement;movement=null;old.cancel();shown=target;}step=0;}
    @Override protected void onDetachedFromWindow(){cancelMotion();super.onDetachedFromWindow();}
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);if(visibility!=VISIBLE)cancelMotion();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility!=VISIBLE)cancelMotion();}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int desiredWidth=dpInt(180),desiredHeight=dpInt(mode==PROGRESS?27:17);
        setMeasuredDimension(resolveSize(desiredWidth,widthSpec),resolveSize(desiredHeight,heightSpec));
    }
    private int dpInt(int value){return Math.round(dp(value));}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(Float.isNaN(shown)||getWidth()<=0)return;
        if(mode==BLOCKS)drawBlocks(canvas);else drawTrack(canvas);
    }
    private void drawBlocks(Canvas c){
        float left=getPaddingLeft(),right=getWidth()-getPaddingRight(),gap=dp(3),width=(right-left-gap*(BLOCK_COUNT-1))/BLOCK_COUNT;
        if(width<=0)return;
        float h=Math.min(dp(6),Math.max(1,getHeight()-getPaddingTop()-getPaddingBottom()));
        float y=(getHeight()-h)/2f,elapsed=shown*BLOCK_COUNT,radius=h/2f;
        for(int i=0;i<BLOCK_COUNT;i++){
            float x=left+i*(width+gap),remaining=Math.max(0,Math.min(1,i+1-elapsed));
            paint.setColor(quiet);c.drawRoundRect(x,y,x+width,y+h,radius,radius,paint);
            if(remaining>0){paint.setColor(foreground);paint.setAlpha(Math.round(40+remaining*200));
                c.drawRoundRect(x,y,x+width,y+h,radius,radius,paint);}
        }
        paint.setAlpha(255);
    }
    private void drawTrack(Canvas c){
        float left=getPaddingLeft()+dp(7),right=getWidth()-getPaddingRight()-dp(7);if(right<=left)return;
        float y=getHeight()-getPaddingBottom()-dp(4),h=dp(3),x=left+(right-left)*shown;
        paint.setStyle(Paint.Style.FILL);paint.setColor(track);c.drawRoundRect(left,y-h/2,right,y+h/2,h/2,h/2,paint);
        paint.setColor(foreground);if(x>left)c.drawRoundRect(left,y-h/2,x,y+h/2,h/2,h/2,paint);
        // A tiny walking figure moves only during an actual progress transition.
        float swing=movement==null?0f:(float)Math.sin(step*Math.PI*2)*dp(1.5f);
        float cx=Math.max(left,Math.min(right,x)),top=y-dp(14);
        paint.setColor(foreground);paint.setStyle(Paint.Style.FILL);c.drawCircle(cx,top,dp(2),paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(1.5f));
        c.drawLine(cx,top+dp(3),cx,top+dp(8),paint);
        c.drawLine(cx,top+dp(5),cx-dp(3),top+dp(7),paint);c.drawLine(cx,top+dp(5),cx+dp(3),top+dp(6),paint);
        c.drawLine(cx,top+dp(8),cx-dp(2.5f)+swing,top+dp(11),paint);c.drawLine(cx,top+dp(8),cx+dp(2.5f)-swing,top+dp(11),paint);
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);
    }
}
