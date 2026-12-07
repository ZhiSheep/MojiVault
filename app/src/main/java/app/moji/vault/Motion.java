package app.moji.vault;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** Small, consistent motions which follow the system animation setting. */
final class Motion {
    static final Interpolator EASE_OUT=new PathInterpolator(.2f,.72f,.2f,1f);
    private Motion(){}

    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}

    static void enter(View view){
        if(!enabled())return;
        view.setAlpha(0f);view.setTranslationY(Ui.dp(view.getContext(),4));
        view.animate().alpha(1f).translationY(0f).setDuration(190).setInterpolator(EASE_OUT).start();
    }

    static void settle(View view){
        if(view==null)return;
        view.animate().cancel();
        if(!enabled()){view.setTranslationX(0);view.setAlpha(1f);return;}
        view.animate().translationX(0).alpha(1f).setDuration(160).setInterpolator(EASE_OUT).start();
    }

    static void reset(View view){
        if(view==null)return;
        view.animate().cancel();view.setTranslationX(0f);view.setAlpha(1f);
    }

    // The listener never consumes touch events; View retains normal click and accessibility handling.
    @SuppressLint("ClickableViewAccessibility")
    static void pressFeedback(View view){
        view.setOnTouchListener((v,event)->{
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                boolean down=action==MotionEvent.ACTION_DOWN && enabled();
                v.animate().cancel();
                if(!enabled()){v.setScaleX(1f);v.setScaleY(1f);}
                else v.animate().scaleX(down?(Ui.referenceIcons(v.getContext())?.97f:.95f):1f).scaleY(down?(Ui.referenceIcons(v.getContext())?.97f:.95f):1f)
                        .setDuration(down?100:180).setInterpolator(EASE_OUT).start();
            }
            return false;
        });
    }
}
