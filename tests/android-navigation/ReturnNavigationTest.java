package test.moji.navigation;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercises navigation and local data on a disposable emulator only. */
public final class ReturnNavigationTest extends Instrumentation {
    interface Checked { void run() throws Exception; }
    interface Condition { boolean ready() throws Exception; }
    private final Map<String,Integer> before = new HashMap<>(), delta = new HashMap<>();
    private final AtomicInteger homeReturns = new AtomicInteger();
    private Throwable callbackFailure;
    private int homeResumes;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    private static void expect(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
    private static Field field(Object owner,String name) throws Exception {
        Field f=owner.getClass().getDeclaredField(name); f.setAccessible(true); return f;
    }
    private static Method method(Object owner,String name,Class<?>... params) throws Exception {
        Method m=owner.getClass().getDeclaredMethod(name,params); m.setAccessible(true); return m;
    }
    private static boolean hasComposition(View v) throws Exception {
        return (Boolean)v.getClass().getMethod("getHasComposition").invoke(v);
    }
    private void main(Checked action) throws Exception {
        Throwable[] failure={null};
        runOnMainSync(()->{try{action.run();}catch(Throwable error){failure[0]=error;}});
        if(failure[0]!=null) throw new Exception(failure[0]);
    }
    private void until(Condition condition,String why) throws Exception {
        long end=SystemClock.uptimeMillis()+30000;
        while(SystemClock.uptimeMillis()<end) {
            boolean[] ready={false}; main(()->ready[0]=condition.ready());
            if(ready[0]) return;
            Thread.sleep(100);
        }
        throw new AssertionError(why);
    }
    private String knowledgeCount(Activity activity) throws Exception {
        Object home=field(activity,"homeCompose").get(activity);
        Object data=method(home,"getData").invoke(home);
        return (String)method(data,"getKnowledgeCount").invoke(data);
    }
    private Activity child(Activity parent,String name) throws Exception {
        Class<?> type=getTargetContext().getClassLoader().loadClass("app.moji.vault."+name);
        ActivityMonitor monitor=addMonitor(type.getName(),null,false);
        main(()->parent.startActivity(new Intent(parent,type)));
        Activity result=waitForMonitorWithTimeout(monitor,30000); removeMonitor(monitor);
        expect(result!=null,name+" did not open"); return result;
    }
    private static void touch(Activity activity,int action,float x,float y,long start) {
        MotionEvent event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,x,y,0);
        try { activity.dispatchTouchEvent(event); } finally { event.recycle(); }
    }
    @Override public void onStart() {
        Bundle out=new Bundle(); Activity root=null; Application app=null; boolean success=false;
        String fixture="navigation-test-"+UUID.randomUUID(); Object notes=null; Method remove=null; long fixtureId=0; String fixtureRevision=null;
        Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreResumed(Activity a) {
                try {
                    String name=a.getClass().getSimpleName();
                    if(name.equals("MainActivity")) {
                        before.put("home-notice",field(a,"noticeRevision").getInt(a));
                        before.put("home-time",field(a,"timeRevision").getInt(a));
                        before.put("home-knowledge",field(a,"knowledgeRevision").getInt(a));
                    } else if(name.equals("TimeActivity")||name.equals("KnowledgeActivity")||name.equals("NotificationsActivity")) {
                        before.put(name,field(a,"generation").getInt(a));
                    }
                } catch(Throwable error) { callbackFailure=error; }
            }
            @Override public void onActivityPostResumed(Activity a) {
                try {
                    String name=a.getClass().getSimpleName();
                    if(name.equals("MainActivity")) {
                        if(homeResumes++>0) {
                            delta.put("home-notice",field(a,"noticeRevision").getInt(a)-before.get("home-notice"));
                            delta.put("home-time",field(a,"timeRevision").getInt(a)-before.get("home-time"));
                            delta.put("home-knowledge",field(a,"knowledgeRevision").getInt(a)-before.get("home-knowledge"));
                            homeReturns.incrementAndGet();
                        }
                    } else if(before.containsKey(name)) delta.put(name,field(a,"generation").getInt(a)-before.get(name));
                } catch(Throwable error) { callbackFailure=error; }
            }
            public void onActivityCreated(Activity a,Bundle b) {} public void onActivityStarted(Activity a) {}
            public void onActivityResumed(Activity a) {} public void onActivityPaused(Activity a) {}
            public void onActivityStopped(Activity a) {} public void onActivitySaveInstanceState(Activity a,Bundle b) {}
            public void onActivityDestroyed(Activity a) {}
        };
        try {
            Context context=getTargetContext(); app=(Application)context.getApplicationContext(); app.registerActivityLifecycleCallbacks(callbacks);
            ClassLoader loader=context.getClassLoader();
            root=startActivitySync(new Intent(context,loader.loadClass("app.moji.vault.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Activity home=root;
            until(()->!knowledgeCount(home).equals("—"),"home data did not load");
            Object shell=field(home,"shell").get(home); View content=(View)method(shell,"getContent").invoke(shell);
            until(()->hasComposition(content),"home composition did not start");
            main(()->{
                ViewGroup parent=(ViewGroup)content.getParent(); int index=parent.indexOfChild(content);
                ViewGroup.LayoutParams params=content.getLayoutParams(); parent.removeView(content);
                expect(hasComposition(content),"home composition was discarded on detach");
                parent.addView(content,index,params);
            });
            Method route=method(home,"route",String.class);
            for(String page:new String[]{"tools","settings","appearance","settings"}) {
                main(()->route.invoke(home,page));
                until(()->page.equals(field(home,"page").get(home))&&content.getWidth()>0,"main page did not appear: "+page);
                Thread.sleep(300);
            }
            main(()->{
                float density=home.getResources().getDisplayMetrics().density;
                long start=SystemClock.uptimeMillis(); float x=density,y=200*density;
                touch(home,MotionEvent.ACTION_DOWN,x,y,start);
                touch(home,MotionEvent.ACTION_MOVE,x+40*density,y,start);
                touch(home,MotionEvent.ACTION_MOVE,x+120*density,y,start);
                touch(home,MotionEvent.ACTION_UP,x+120*density,y,start);
            });
            until(()->"home".equals(field(home,"page").get(home)),"main page swipe did not return home");
            Class<?> store=loader.loadClass("app.moji.vault.NotesStore");
            Method get=store.getDeclaredMethod("get",Context.class); get.setAccessible(true); notes=get.invoke(null,context);
            Method count=store.getDeclaredMethod("count",Context.class); count.setAccessible(true);
            Class<?> bookmarks=loader.loadClass("app.moji.vault.Bookmarks"); Method bookmarkCount=bookmarks.getDeclaredMethod("count",Context.class); bookmarkCount.setAccessible(true);
            Method save=method(notes,"save",long.class,String.class,String.class,String.class,String.class,String.class,String.class);
            Method rows=method(notes,"rows",String.class,String.class,int.class); remove=method(notes,"remove",long.class,String.class);
            for(String name:new String[]{"TimeActivity","KnowledgeActivity","NotificationsActivity"}) {
                Activity screen=child(home,name);
                until(()->delta.containsKey(name),name+" did not resume");
                main(()->expect(delta.get(name)==0,name+" repeated its initial data load"));
                if(name.equals("TimeActivity")) {
                    until(()->field(screen,"composeList").get(screen)!=null,"time list did not load");
                    save.invoke(notes,0L,"",fixture,"fixture","","",UUID.randomUUID().toString());
                    @SuppressWarnings("unchecked") List<Object> items=(List<Object>)rows.invoke(notes,fixture,"",4);
                    expect(items.size()==1,"fixture note could not be located"); Object row=items.get(0);
                    fixtureId=field(row,"id").getLong(row); fixtureRevision=(String)field(row,"revision").get(row);
                } else {
                    until(()->{ViewGroup results=(ViewGroup)field(screen,"results").get(screen); return results!=null&&results.getChildCount()>0;},name+" did not load");
                }
                int previous=homeReturns.get();
                until(()->screen.hasWindowFocus(),name+" did not receive focus");
                if(name.equals("KnowledgeActivity")) sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                else if(name.equals("NotificationsActivity")) main(()->{
                    float density=screen.getResources().getDisplayMetrics().density;
                    long start=SystemClock.uptimeMillis(); float x=density,y=200*density;
                    touch(screen,MotionEvent.ACTION_DOWN,x,y,start);
                    touch(screen,MotionEvent.ACTION_MOVE,x+40*density,y,start);
                    touch(screen,MotionEvent.ACTION_MOVE,x+120*density,y,start);
                    touch(screen,MotionEvent.ACTION_UP,x+120*density,y,start);
                });
                else main(screen::finish);
                until(()->homeReturns.get()>previous,"home did not resume after "+name);
                main(()->{
                    expect(callbackFailure==null,"lifecycle measurement failed: "+callbackFailure);
                    expect(delta.get("home-notice")==0&&delta.get("home-time")==0&&delta.get("home-knowledge")==0,
                        "home reloaded data during the return callback");
                });
                int expected=((Integer)count.invoke(null,context))+((Integer)bookmarkCount.invoke(null,context));
                until(()->Integer.toString(expected).equals(knowledgeCount(home)),"home did not refresh after returning from "+name);
            }
            Object oldShell=field(home,"shell").get(home); View oldContent=(View)method(oldShell,"getContent").invoke(oldShell);
            main(()->method(home,"draw").invoke(home));
            main(()->expect(!hasComposition(oldContent),"replacing the theme retained the old composition"));
            Object replacement=field(home,"shell").get(home); View newContent=(View)method(replacement,"getContent").invoke(replacement);
            until(()->hasComposition(newContent),"replacement composition did not start");
            success=true; out.putString("result","PASS: return refresh, page state, initial loads and composition lifecycle");
        } catch(Throwable failure) {
            java.io.StringWriter trace=new java.io.StringWriter(); failure.printStackTrace(new java.io.PrintWriter(trace)); out.putString("result","FAIL: "+trace);
        } finally {
            if(notes!=null&&remove!=null&&fixtureId!=0) try { remove.invoke(notes,fixtureId,fixtureRevision); } catch(Exception ignored) {}
            if(root!=null) { Activity done=root; runOnMainSync(done::finish); }
            if(app!=null) app.unregisterActivityLifecycleCallbacks(callbacks);
            finish(success?0:1,out);
        }
    }
}
