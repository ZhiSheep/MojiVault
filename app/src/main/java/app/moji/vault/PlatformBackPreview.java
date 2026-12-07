package app.moji.vault;

import android.view.View;
import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedCallback;

/** Connect the system edge gesture to the current page without capturing its contents. */
final class PlatformBackPreview extends OnBackPressedCallback {
    private final MojiActivity activity;
    private View root;
    private float originX,originAlpha;
    private boolean fromRight;

    PlatformBackPreview(MojiActivity activity){super(true);this.activity=activity;}

    @Override public void handleOnBackStarted(BackEventCompat event){
        cancelPreview();
        if(!Motion.enabled()||GlassMenu.showing(activity)||GlassCalendar.showing(activity)||!activity.previewRootOnBack())return;
        Ui.finishPageTransition(activity);
        root=Ui.pageRoot(activity);
        if(root==null)return;
        root.animate().cancel();originX=root.getTranslationX();originAlpha=root.getAlpha();
        fromRight=event.getSwipeEdge()==BackEventCompat.EDGE_RIGHT;
    }
    @Override public void handleOnBackProgressed(BackEventCompat event){
        if(root==null)return;
        if(!Motion.enabled()){cancelPreview();return;}
        if(root!=Ui.pageRoot(activity)){root=null;return;}
        float p=Math.max(0f,Math.min(1f,event.getProgress()));
        float shift=Ui.dp(activity,24)*p;
        root.setTranslationX(originX+(fromRight?-shift:shift));
        root.setAlpha(originAlpha*(1f-.035f*p));
    }
    @Override public void handleOnBackCancelled(){
        View previous=root;root=null;
        Motion.settle(previous);
    }
    @Override public void handleOnBackPressed(){
        View previous=root;root=null;
        performBack();
        if(activity.isFinishing()&&previous!=null&&fromRight&&Motion.enabled())
            activity.overridePendingTransition(R.anim.moji_close_enter_right,R.anim.moji_close_exit_left);
        if(!activity.isFinishing()&&previous!=null&&previous==Ui.pageRoot(activity))Motion.settle(previous);
    }
    void performBack(){
        // Delegate to the existing editor, dialog and navigation logic exactly once.
        setEnabled(false);
        try{activity.onBackPressed();}finally{setEnabled(true);}
    }
    void cancelPreview(){
        if(root!=null){Motion.reset(root);root=null;}
    }
}
