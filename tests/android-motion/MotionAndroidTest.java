package test.moji.motion;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

/** Real-view checks on a disposable emulator; no personal records or account data are used. */
public final class MotionAndroidTest extends Instrumentation {
    interface Checked {void run() throws Exception;}
    interface Condition {boolean ready() throws Exception;}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void expect(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private void main(Checked action) throws Exception {
        Throwable[] failure={null};
        runOnMainSync(()->{try{action.run();}catch(Throwable error){failure[0]=error;}});
        if(failure[0]!=null)throw new Exception(failure[0]);
    }
    private void until(Condition condition,String why) throws Exception {
        long end=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<end){boolean[] ready={false};main(()->ready[0]=condition.ready());if(ready[0])return;Thread.sleep(100);}
        throw new AssertionError(why);
    }
    private static void touch(Activity activity,int action,float x,float y,long start){
        MotionEvent event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,x,y,0);
        try{activity.dispatchTouchEvent(event);}finally{event.recycle();}
    }
    @Override public void onStart(){
        Bundle out=new Bundle();Activity activity=null;boolean success=false;
        try{
            Context context=getTargetContext();ClassLoader loader=context.getClassLoader();
            Class<?> screen=loader.loadClass("app.moji.vault.ContentHubActivity");
            Intent launch=new Intent(context,screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(launch);waitForIdleSync();final Activity current=activity;
            Class<?> ui=loader.loadClass("app.moji.vault.Ui");
            Method window=ui.getDeclaredMethod("window",Activity.class,View.class,boolean.class);window.setAccessible(true);
            FrameLayout[] pages=new FrameLayout[3];ViewGroup[] hosts=new ViewGroup[1];
            main(()->{
                ViewGroup host=current.findViewById(android.R.id.content);hosts[0]=host;
                for(int i=0;i<pages.length;i++)pages[i]=new FrameLayout(current);
                window.invoke(null,current,pages[0],false);
                window.invoke(null,current,pages[1],true);
                if(ValueAnimator.areAnimatorsEnabled())expect(host.getChildCount()==2,"previous page disappeared before the new page appeared");
                window.invoke(null,current,pages[2],true);
            });
            until(()->hosts[0].getChildCount()==1&&hosts[0].getChildAt(0)==pages[2],"rapid page changes left an old page attached");
            main(()->{expect(Math.abs(pages[2].getAlpha()-1f)<.01f,"new page did not settle");expect(!pages[2].isClickable(),"temporary touch interception remained enabled");});
            Method setPage=screen.getDeclaredMethod("setPage",String.class);setPage.setAccessible(true);
            Method getPage=screen.getDeclaredMethod("getPage$app");getPage.setAccessible(true);
            main(()->{
                setPage.invoke(current,"detail");float density=current.getResources().getDisplayMetrics().density;
                long now=SystemClock.uptimeMillis();float x=density,y=200*density;
                touch(current,MotionEvent.ACTION_DOWN,x,y,now);
                touch(current,MotionEvent.ACTION_MOVE,x+40*density,y,now);
                touch(current,MotionEvent.ACTION_MOVE,x+120*density,y,now);
                touch(current,MotionEvent.ACTION_UP,x+120*density,y,now);
                expect("reading".equals(getPage.invoke(current)),"committed swipe did not return to the previous page");
                expect(Math.abs(pages[2].getTranslationX())<.01f,"destination inherited the drag offset");
            });
            Class<?> motion=loader.loadClass("app.moji.vault.TimeSheetMotion");
            Constructor<?> constructor=motion.getDeclaredConstructor(View.class,View.class);constructor.setAccessible(true);
            Method prepare=motion.getDeclaredMethod("prepare"),start=motion.getDeclaredMethod("start"),drag=motion.getDeclaredMethod("drag",float.class),settle=motion.getDeclaredMethod("settle"),close=motion.getDeclaredMethod("close",Runnable.class);
            for(Method method:new Method[]{prepare,start,drag,settle,close})method.setAccessible(true);
            View[] sheet=new View[2];Object[] controller={null};AtomicInteger closed=new AtomicInteger();
            main(()->{
                sheet[0]=new View(current);sheet[1]=new View(current);
                pages[2].addView(sheet[0],new FrameLayout.LayoutParams(20,20));pages[2].addView(sheet[1],new FrameLayout.LayoutParams(20,20));
                controller[0]=constructor.newInstance(sheet[0],sheet[1]);prepare.invoke(controller[0]);start.invoke(controller[0]);
                float before=sheet[0].getAlpha();drag.invoke(controller[0],10f);
                if(ValueAnimator.areAnimatorsEnabled())expect(Math.abs(sheet[0].getAlpha()-before)<.01f,"dragging an entering sheet caused an opacity jump");
                settle.invoke(controller[0]);
            });
            until(()->Math.abs(sheet[0].getTranslationY())<.01f&&Math.abs(sheet[0].getAlpha()-1f)<.01f,"sheet did not settle after cancelling the drag");
            main(()->close.invoke(controller[0],(Runnable)closed::incrementAndGet));
            until(()->closed.get()==1,"sheet did not finish closing");
            success=true;out.putString("result","PASS: real page transitions, swipe back and sheet interruption");
        }catch(Throwable failure){java.io.StringWriter trace=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(trace));out.putString("result","FAIL: "+trace);}
        finally{if(activity!=null){Activity done=activity;runOnMainSync(done::finish);}finish(success?0:1,out);}
    }
}
