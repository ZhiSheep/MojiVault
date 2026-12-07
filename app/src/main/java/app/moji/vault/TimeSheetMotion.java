package app.moji.vault;

import android.view.View;

/** A subtle whole-panel transition; never stretches a card snapshot. */
final class TimeSheetMotion {
    private final View panel,scrim;
    private final int distance;
    private boolean started,closing,disposed,dragging;
    private float dragOrigin,dragScrimAlpha;

    TimeSheetMotion(View panel,View scrim){
        this.panel=panel;this.scrim=scrim;distance=Ui.dp(panel.getContext(),8);
    }

    /** Apply before showing the window so its first frame already matches the transition. */
    void prepare(){
        if(disposed)return;
        panel.animate().cancel();scrim.animate().cancel();
        boolean animate=Motion.enabled();
        panel.setTranslationY(animate?distance:0f);panel.setAlpha(animate?0f:1f);
        panel.setScaleX(1f);panel.setScaleY(1f);
        scrim.setAlpha(animate?0f:1f);
    }
    void start(){
        if(disposed||started)return;started=true;
        if(!Motion.enabled()){
            panel.setTranslationY(0f);panel.setAlpha(1f);panel.setScaleX(1f);panel.setScaleY(1f);scrim.setAlpha(1f);return;
        }
        panel.animate().alpha(1f).translationY(0f).setDuration(210).setInterpolator(Motion.EASE_OUT).start();
        scrim.animate().alpha(1f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
    }
    void drag(float amount){
        if(disposed||closing)return;
        if(!dragging){
            panel.animate().cancel();scrim.animate().cancel();
            dragOrigin=Math.max(0f,panel.getTranslationY());dragScrimAlpha=scrim.getAlpha();dragging=true;
            if(Motion.enabled())panel.animate().alpha(1f).setDuration(110).setInterpolator(Motion.EASE_OUT).start();
            else panel.setAlpha(1f);
        }
        float dragged=Math.max(0f,amount);
        float offset=dragOrigin+dragged;
        panel.setTranslationY(offset);
        float progress=Math.min(1f,dragged/Math.max(1f,panel.getHeight()));
        scrim.setAlpha(dragScrimAlpha*(1f-progress*.55f));
    }
    void settle(){
        if(disposed||closing)return;dragging=false;panel.animate().cancel();scrim.animate().cancel();
        if(!Motion.enabled()){panel.setTranslationY(0f);panel.setAlpha(1f);scrim.setAlpha(1f);return;}
        panel.animate().translationY(0f).alpha(1f).setDuration(170).setInterpolator(Motion.EASE_OUT).start();
        scrim.animate().alpha(1f).setDuration(170).setInterpolator(Motion.EASE_OUT).start();
    }
    void close(Runnable done){
        if(disposed||closing)return;closing=true;dragging=false;
        panel.animate().cancel();scrim.animate().cancel();
        if(!Motion.enabled()){done.run();return;}
        float end=Math.max(0f,panel.getTranslationY())+Ui.dp(panel.getContext(),24);
        panel.animate().translationY(end).alpha(0f).setDuration(180).setInterpolator(Motion.EASE_OUT).withEndAction(done).start();
        scrim.animate().alpha(0f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
    }
    void dispose(){
        if(disposed)return;disposed=true;panel.animate().cancel();scrim.animate().cancel();
    }
}
