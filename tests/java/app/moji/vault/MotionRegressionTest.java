package app.moji.vault;

import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;

/** Exercises interrupted page changes and gesture sequences with deterministic animation frames. */
public final class MotionRegressionTest {
    private static void expect(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void near(float actual,float expected,String reason){expect(Math.abs(actual-expected)<.001f,reason+": "+actual);}
    private static final class Screen extends MojiActivity {
        int backs,previewFinishes;boolean replace,finish,custom,lastCommit;float previewProgress;
        View replacement;
        Screen(){testContent().addView(new View(this),new ViewGroup.LayoutParams(-1,-1));}
        @Override public void onBackPressed(){
            backs++;
            if(finish)finish();
            else if(replace){replacement=new View(this);PageTransition.start(testContent(),replacement);}
        }
        @Override protected boolean startBackPreview(boolean right){return custom;}
        @Override protected void updateBackPreview(float progress){previewProgress=progress;}
        @Override protected void finishBackPreview(boolean commit){previewFinishes++;lastCommit=commit;}
        void pause(){super.onPause();}
        void touch(int action,float x,float y){dispatchTouchEvent(new MotionEvent(action,x,y));}
    }
    private static void gesture(Screen screen,boolean right,boolean commit){
        float edge=right?399f:1f,sign=right?-1f:1f;
        screen.touch(MotionEvent.ACTION_DOWN,edge,200);
        screen.touch(MotionEvent.ACTION_MOVE,edge+sign*40,200);
        screen.touch(MotionEvent.ACTION_MOVE,edge+sign*(commit?120:60),200);
        screen.touch(MotionEvent.ACTION_UP,edge+sign*(commit?120:60),200);
    }
    private static void pageTransitions(){
        Screen screen=new Screen();ViewGroup host=screen.testContent();View first=host.getChildAt(0),second=new View(screen),third=new View(screen);
        PageTransition.start(host,second);
        expect(host.getChildCount()==2&&PageTransition.currentPage(host)==second,"incoming page should cover the retained page");
        expect(first.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,"outgoing page should not remain accessible");
        expect(second.isClickable(),"incoming page should prevent taps falling through");
        ViewPropertyAnimator.finishAll();
        expect(host.getChildCount()==2&&second.getAlpha()==0f,"old page must stay until incoming content is laid out");
        PageTransition.finishPending(host);
        expect(host.getChildCount()==1&&host.getChildAt(0)==second&&!second.isClickable(),"interruption should finish the prior transition");
        expect(second.getViewTreeObserver().listenerCount()==0,"interrupted layout listener must be removed");
        second.getViewTreeObserver().dispatchPreDraw();
        PageTransition.start(host,third);
        third.getViewTreeObserver().dispatchPreDraw();
        ViewPropertyAnimator.finishAll();
        expect(host.getChildCount()==1&&host.getChildAt(0)==third,"rapid transitions must leave only the newest page");
        near(third.getAlpha(),1f,"new page should become fully visible");
        expect(!third.isClickable(),"temporary touch interception should be restored");
    }
    private static void backGestures(){
        Screen same=new Screen();View root=Ui.pageRoot(same);gesture(same,false,true);
        expect(same.backs==1,"committed swipe should navigate once");expect(root.getTranslationX()>0,"same-root content must not jump to the origin on release");
        ViewPropertyAnimator.finishAll();near(root.getTranslationX(),0,"same-root content should settle after navigating");
        Screen threshold=new Screen();View thresholdRoot=Ui.pageRoot(threshold);
        threshold.touch(MotionEvent.ACTION_DOWN,1,200);threshold.touch(MotionEvent.ACTION_MOVE,34,200);
        expect(thresholdRoot.getTranslationX()<1f,"recognizing the edge gesture must not move the page abruptly");
        threshold.touch(MotionEvent.ACTION_CANCEL,34,200);ViewPropertyAnimator.finishAll();
        Screen cancelled=new Screen();View old=Ui.pageRoot(cancelled);gesture(cancelled,false,false);
        expect(cancelled.backs==0,"cancelled swipe should not navigate");ViewPropertyAnimator.finishAll();near(old.getTranslationX(),0,"cancelled swipe should settle");
        Screen replacement=new Screen();replacement.replace=true;View outgoing=Ui.pageRoot(replacement);gesture(replacement,false,true);
        expect(outgoing.getTranslationX()>0,"outgoing page should continue in the swipe direction");
        expect(replacement.replacement.getTranslationX()==0,"new page should not inherit the drag offset");
        replacement.replacement.getViewTreeObserver().dispatchPreDraw();
        ViewPropertyAnimator.finishAll();expect(replacement.testContent().getChildCount()==1,"outgoing page should be removed after navigation");
        Screen right=new Screen();right.finish=true;View leaving=Ui.pageRoot(right);gesture(right,true,true);
        expect(right.isFinishing()&&leaving.getTranslationX()<0,"right-edge swipe must keep moving left on exit");
        expect(right.enterAnimation==R.anim.moji_close_enter_right&&right.exitAnimation==R.anim.moji_close_exit_left,"right-edge exit should use mirrored window motion");
        Screen multi=new Screen();View moving=Ui.pageRoot(multi);multi.touch(MotionEvent.ACTION_DOWN,1,200);multi.touch(MotionEvent.ACTION_MOVE,45,200);
        multi.touch(MotionEvent.ACTION_POINTER_DOWN,45,200);multi.touch(MotionEvent.ACTION_UP,140,200);ViewPropertyAnimator.finishAll();
        expect(multi.backs==0,"a second finger must cancel the swipe");near(moving.getTranslationX(),0,"cancelled multi-touch should settle");
        Screen modal=new Screen();View under=Ui.pageRoot(modal);GlassMenu.open=true;gesture(modal,false,true);GlassMenu.open=false;
        near(under.getTranslationX(),0,"an open menu should not drag the page underneath");
        Screen preview=new Screen();preview.custom=true;gesture(preview,false,true);
        expect(preview.previewFinishes==1&&preview.lastCommit&&preview.backs==0,"custom preview should handle its own commit");
        Screen release=new Screen();release.custom=true;release.touch(MotionEvent.ACTION_DOWN,1,200);
        release.touch(MotionEvent.ACTION_MOVE,34,200);expect(release.previewProgress<.005f,"custom preview should start without a jump");
        release.touch(MotionEvent.ACTION_UP,121,200);
        near(release.previewProgress,88f/368f,"custom preview should finish at the finger's release position");
        Screen interrupted=new Screen();interrupted.custom=true;interrupted.touch(MotionEvent.ACTION_DOWN,1,200);
        interrupted.touch(MotionEvent.ACTION_MOVE,100,200);float lastProgress=interrupted.previewProgress;
        interrupted.touch(MotionEvent.ACTION_CANCEL,1,200);
        expect(!interrupted.lastCommit&&interrupted.previewProgress==lastProgress,"cancel must settle from the last visible position");
        Screen paused=new Screen();paused.custom=true;paused.touch(MotionEvent.ACTION_DOWN,1,200);paused.touch(MotionEvent.ACTION_MOVE,60,200);paused.pause();
        expect(paused.previewFinishes==1&&!paused.lastCommit,"backgrounding must cancel an active preview");
        ValueAnimator.enabled=false;Screen disabled=new Screen();View still=Ui.pageRoot(disabled);gesture(disabled,false,true);
        expect(disabled.backs==1,"swipe must still work with animations disabled");near(still.getTranslationX(),0,"disabled animations should not move the page");
        ValueAnimator.enabled=true;
    }
    private static void sheet(){
        Screen screen=new Screen();View panel=new View(screen),scrim=new View(screen);TimeSheetMotion motion=new TimeSheetMotion(panel,scrim);
        motion.prepare();motion.start();motion.drag(10);
        near(panel.getAlpha(),0,"drag during entrance must not jump to full opacity");near(panel.getTranslationY(),18,"drag should continue from the current sheet position");
        motion.settle();ViewPropertyAnimator.finishAll();near(panel.getTranslationY(),0,"cancelled drag should settle");
        near(panel.getAlpha(),1,"settled sheet should be visible");near(scrim.getAlpha(),1,"settled background should be visible");
        final int[] closed={0};motion.close(()->closed[0]++);ViewPropertyAnimator.finishAll();
        expect(closed[0]==1,"closing callback should run once");near(panel.getScaleX(),1,"sheet must not stretch");near(panel.getScaleY(),1,"sheet must not stretch");
        ValueAnimator.enabled=false;TimeSheetMotion noMotion=new TimeSheetMotion(panel,scrim);noMotion.prepare();noMotion.start();noMotion.drag(30);noMotion.settle();
        near(panel.getTranslationY(),0,"disabled-motion drag should settle immediately");ValueAnimator.enabled=true;
    }
    public static void main(String[] args){pageTransitions();backGestures();sheet();System.out.println("PASS: page interruptions, back gestures and sheet continuity");}
}
