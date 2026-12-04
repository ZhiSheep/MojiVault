package app.moji.vault;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import java.time.LocalDate;

/** A short-lived, in-memory bridge between a visible time card and its detail sheet. */
final class TimeSheetMotion {
    static final class Origin {
        Rect screenBounds;
        final Bitmap image;
        final String revision;
        final long id;
        final LocalDate date;
        final boolean past;
        Origin(Rect screenBounds,Bitmap image,String revision,long id,LocalDate date,boolean past){
            this.screenBounds=new Rect(screenBounds);this.image=image;this.revision=revision;this.id=id;this.date=date;this.past=past;
        }
    }
    private final Window window;
    private final FrameLayout layer;
    private final View panel,scrim;
    private final TimeDetailCompose detail;
    private final Origin origin;
    private final int distance;
    private final float sourceRadius,targetRadius;
    private final Runnable fallback=this::fallbackOpen;
    private CardBridge bridge;
    private Rect targetWindow;
    private ValueAnimator animation;
    private float progress,dragStart;
    private boolean started,closing,disposed,shared;

    TimeSheetMotion(Window window,FrameLayout layer,View panel,View scrim,TimeDetailCompose detail,Origin origin){
        this.window=window;this.layer=layer;this.panel=panel;this.scrim=scrim;this.detail=detail;this.origin=origin;
        distance=Ui.dp(layer.getContext(),24);
        int start=Ui.apple(layer.getContext())?19:25,end=22;
        if(Ui.style(layer.getContext())==1){start=Math.max(4,Math.round(start*.42f));end=Math.max(4,Math.round(end*.42f));}
        sourceRadius=Ui.dp(layer.getContext(),start);targetRadius=Ui.dp(layer.getContext(),end);
    }
    void start(){
        if(disposed)return;
        if(origin==null||origin.image.isRecycled()||!Motion.enabled()){fallbackOpen();return;}
        panel.setAlpha(0f);scrim.setAlpha(0f);detail.setHeroOpacity(0f);
        bridge=new CardBridge();layer.addView(bridge,new FrameLayout.LayoutParams(-1,-1));
        layer.postDelayed(fallback,350);
        beginIfReady();
    }
    void target(Rect bounds){
        if(disposed||started||bounds==null||bounds.width()<=0||bounds.height()<=0)return;
        targetWindow=new Rect(bounds);beginIfReady();
    }
    private void beginIfReady(){
        if(disposed||started||bridge==null||targetWindow==null||!layer.isAttachedToWindow())return;
        started=true;shared=true;layer.removeCallbacks(fallback);progress=0f;dragStart=0f;
        apply(0f);animateTo(1f,330,()->{removeBridge();detail.setHeroOpacity(1f);});
    }
    private void fallbackOpen(){
        if(disposed||started)return;started=true;shared=false;removeBridge();detail.setHeroOpacity(1f);
        scrim.setAlpha(1f);panel.setTranslationY(0f);panel.setAlpha(1f);
        if(Motion.enabled()){
            panel.setAlpha(0f);panel.setTranslationY(distance);
            panel.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(Motion.EASE_OUT).start();
            scrim.setAlpha(0f);scrim.animate().alpha(1f).setDuration(180).start();
        }
    }
    void drag(float amount){
        if(disposed||closing)return;
        if(animation!=null){animation.cancel();animation=null;progress=1f;removeBridge();detail.setHeroOpacity(1f);panel.setAlpha(1f);scrim.setAlpha(1f);}
        panel.animate().cancel();panel.setTranslationY(Math.max(0f,amount));
    }
    void settle(){
        if(disposed||closing)return;
        panel.animate().cancel();
        if(!Motion.enabled()){panel.setTranslationY(0f);return;}
        panel.animate().translationY(0f).setDuration(170).setInterpolator(Motion.EASE_OUT).start();
    }
    void close(Rect sourceScreen,boolean unchanged,Runnable done){
        if(disposed||closing)return;closing=true;layer.removeCallbacks(fallback);panel.animate().cancel();scrim.animate().cancel();
        if(!Motion.enabled()){done.run();return;}
        if(shared&&targetWindow!=null&&unchanged&&sourceScreen!=null&&sourceScreen.width()>0&&sourceScreen.height()>0){
            origin.screenBounds=new Rect(sourceScreen);dragStart=panel.getTranslationY();
            if(bridge==null){bridge=new CardBridge();layer.addView(bridge,new FrameLayout.LayoutParams(-1,-1));}
            if(animation!=null){animation.cancel();animation=null;}
            animateTo(0f,Math.max(100,Math.round(250*progress)),done);
        }else{
            if(animation!=null){animation.cancel();animation=null;}
            removeBridge();detail.setHeroOpacity(1f);panel.setAlpha(1f);
            panel.animate().translationY(Math.max(distance,panel.getHeight())).alpha(.9f).setDuration(180).setInterpolator(Motion.EASE_OUT).withEndAction(done).start();
            scrim.animate().alpha(0f).setDuration(160).start();
        }
    }
    private void animateTo(float end,long duration,Runnable done){
        if(animation!=null)animation.cancel();
        ValueAnimator next=ValueAnimator.ofFloat(progress,end);animation=next;
        next.setDuration(duration);next.setInterpolator(Motion.EASE_OUT);
        next.addUpdateListener(value->{progress=(Float)value.getAnimatedValue();apply(progress);});
        next.addListener(new AnimatorListenerAdapter(){
            private boolean cancelled;
            @Override public void onAnimationCancel(Animator ignored){cancelled=true;}
            @Override public void onAnimationEnd(Animator ignored){if(animation==next)animation=null;if(!cancelled&&!disposed)done.run();}
        });
        next.start();
    }
    private static float clamp(float value){return Math.max(0f,Math.min(1f,value));}
    private void apply(float p){
        float hero=clamp((p-.65f)/.35f);
        detail.setHeroOpacity(hero);
        panel.setAlpha(clamp((p-.08f)/.52f));scrim.setAlpha(clamp(p/.65f));panel.setTranslationY(dragStart*p);
        if(bridge!=null){bridge.opacity=1f-hero;bridge.position=p;bridge.invalidate();}
    }
    private RectF localOrigin(){
        int[] location=new int[2];layer.getLocationOnScreen(location);
        return new RectF(origin.screenBounds.left-location[0],origin.screenBounds.top-location[1],origin.screenBounds.right-location[0],origin.screenBounds.bottom-location[1]);
    }
    private RectF localTarget(){
        int[] decor=new int[2],location=new int[2];window.getDecorView().getLocationOnScreen(decor);layer.getLocationOnScreen(location);
        return new RectF(targetWindow.left+decor[0]-location[0],targetWindow.top+decor[1]-location[1]+panel.getTranslationY(),
                targetWindow.right+decor[0]-location[0],targetWindow.bottom+decor[1]-location[1]+panel.getTranslationY());
    }
    private void removeBridge(){if(bridge!=null){layer.removeView(bridge);bridge=null;}}
    void dispose(){
        if(disposed)return;disposed=true;layer.removeCallbacks(fallback);
        if(animation!=null){animation.cancel();animation=null;}panel.animate().cancel();scrim.animate().cancel();removeBridge();
    }
    private final class CardBridge extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Path clip=new Path();
        float position,opacity;
        CardBridge(){super(layer.getContext());setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas canvas){
            if(origin==null||origin.image.isRecycled()||targetWindow==null||opacity<=0f)return;
            RectF from=localOrigin(),to=localTarget();float p=position;
            RectF frame=new RectF(from.left+(to.left-from.left)*p,from.top+(to.top-from.top)*p,
                    from.right+(to.right-from.right)*p,from.bottom+(to.bottom-from.bottom)*p);
            float radius=sourceRadius+(targetRadius-sourceRadius)*p;
            clip.reset();clip.addRoundRect(frame,radius,radius,Path.Direction.CW);
            canvas.save();canvas.clipPath(clip);paint.setAlpha(Math.round(255*opacity));canvas.drawBitmap(origin.image,null,frame,paint);canvas.restore();
        }
    }
}
