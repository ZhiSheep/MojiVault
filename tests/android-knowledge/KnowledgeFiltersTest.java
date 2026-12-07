package test.moji.knowledge;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;

/** Exercises the real filter controls and local stores on a disposable emulator. */
public final class KnowledgeFiltersTest extends Instrumentation {
    interface Checked { void run() throws Exception; }
    interface Condition { boolean ready() throws Exception; }
    private UiAutomation ui;
    private boolean layoutOnly;

    @Override public void onCreate(Bundle args) { super.onCreate(args); layoutOnly="true".equals(args.getString("layout_only")); start(); }
    private static void expect(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
    private static Field field(Object owner,String name) throws Exception {
        Field f=owner.getClass().getDeclaredField(name); f.setAccessible(true); return f;
    }
    private static Method method(Object owner,String name,Class<?>... args) throws Exception {
        Method m=owner.getClass().getDeclaredMethod(name,args); m.setAccessible(true); return m;
    }
    private static Method staticMethod(Class<?> owner,String name,Class<?>... args) throws Exception {
        Method m=owner.getDeclaredMethod(name,args); m.setAccessible(true); return m;
    }
    private void main(Checked action) throws Exception {
        Throwable[] failure={null}; runOnMainSync(()->{try{action.run();}catch(Throwable e){failure[0]=e;}});
        if(failure[0]!=null) throw new Exception(failure[0]);
    }
    private void until(Condition check,String reason) throws Exception {
        long end=SystemClock.uptimeMillis()+60000;
        while(SystemClock.uptimeMillis()<end){if(check.ready())return;Thread.sleep(150);}
        throw new AssertionError(reason);
    }
    private AccessibilityNodeInfo find(String text,boolean exact) {
        AccessibilityNodeInfo root=ui.getRootInActiveWindow(); if(root==null)return null;
        ArrayDeque<AccessibilityNodeInfo> pending=new ArrayDeque<>();pending.add(root);
        while(!pending.isEmpty()) {
            AccessibilityNodeInfo node=pending.removeFirst();
            CharSequence description=node.getContentDescription(), label=node.getText();
            String d=description==null?"":description.toString(),t=label==null?"":label.toString();
            boolean match=exact?text.equals(d)||text.equals(t):d.contains(text)||t.contains(text);
            if(match&&node.isVisibleToUser())return node;
            for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)pending.add(child);}
        }
        return null;
    }
    private boolean visible(String text) { return find(text,false)!=null; }
    private void click(String label) throws Exception {
        until(()->find(label,true)!=null,"control not found: "+label);
        AccessibilityNodeInfo node=find(label,true);
        while(node!=null&&!node.isClickable())node=node.getParent();
        expect(node!=null&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK),"control could not be clicked: "+label);
    }
    private void clickContaining(String label) throws Exception {
        until(()->find(label,false)!=null,"record not found: "+label);
        AccessibilityNodeInfo node=find(label,false);
        while(node!=null&&!node.isClickable())node=node.getParent();
        expect(node!=null&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK),"record could not be clicked: "+label);
    }
    private void search(String value) throws Exception {
        until(()->find("搜索知识库",true)!=null,"search field not found");
        AccessibilityNodeInfo input=find("搜索知识库",true);
        if(!input.isEditable()){
            AccessibilityNodeInfo root=ui.getRootInActiveWindow(); ArrayDeque<AccessibilityNodeInfo> pending=new ArrayDeque<>();
            if(root!=null)pending.add(root);
            while(!pending.isEmpty()){
                AccessibilityNodeInfo node=pending.removeFirst();
                if(node.isEditable()&&node.isVisibleToUser()){input=node;break;}
                for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)pending.add(child);}
            }
        }
        Bundle arguments=new Bundle();
        arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
        if(!input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,arguments)){
            expect(input.performAction(AccessibilityNodeInfo.ACTION_CLICK)||input.performAction(AccessibilityNodeInfo.ACTION_FOCUS),"search field could not be focused");
            sendStringSync(value);
        }
    }
    private void withinScreen(String description,Activity activity) throws Exception {
        until(()->find(description,true)!=null,"filter not visible: "+description);
        Rect bounds=new Rect(); find(description,true).getBoundsInScreen(bounds);
        int width=activity.getResources().getDisplayMetrics().widthPixels;
        expect(bounds.left>=0&&bounds.right<=width&&bounds.width()>=48*activity.getResources().getDisplayMetrics().density,
            "filter clipped or too small: "+description+" "+bounds);
    }
    private void capture(Context context,String name) throws Exception {
        File dir=context.getExternalFilesDir(null); if(dir==null)return;
        Bitmap bitmap=ui.takeScreenshot(); if(bitmap==null)return;
        try(FileOutputStream out=new FileOutputStream(new File(dir,name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
        finally{bitmap.recycle();}
    }
    @SuppressWarnings("unchecked") private void removeFixture(Object store,String token) throws Exception {
        Method rows=method(store,"rows",String.class,String.class,int.class), remove=method(store,"remove",long.class,String.class);
        for(Object row:(List<Object>)rows.invoke(store,token,"",20)){
            String tags=(String)field(row,"tags").get(row);
            if(token.equals(tags))remove.invoke(store,field(row,"id").getLong(row),(String)field(row,"revision").get(row));
        }
    }
    @Override public void onStart() {
        Bundle out=new Bundle(); Activity current=null; boolean success=false;
        Context context=getTargetContext(); SharedPreferences prefs=context.getSharedPreferences("appearance",0);
        boolean hadStyle=prefs.contains("style"),hadTheme=prefs.contains("theme"); int oldStyle=prefs.getInt("style",0),oldTheme=prefs.getInt("theme",0);
        String token="KF"+UUID.randomUUID().toString().substring(0,8);
        String folderA="灵感",folderB="阅读",longFolder="长期收藏的设计资料和项目参考文件夹以及那些值得慢慢整理的灵感与素材"
                +"长期收藏的设计资料和项目参考文件夹以及那些值得慢慢整理的灵感与素材";
        String noteA="好设计，让细节安静下来",noteB="最近想读的书",webA="界面与交互参考",noteLong="长期项目资料";
        Object notes=null,bookmarks=null;
        try {
            ui=getUiAutomation(); ClassLoader loader=context.getClassLoader();
            Class<?> noteClass=loader.loadClass("app.moji.vault.NotesStore"),bookClass=loader.loadClass("app.moji.vault.Bookmarks");
            notes=staticMethod(noteClass,"get",Context.class).invoke(null,context);
            bookmarks=staticMethod(bookClass,"get",Context.class).invoke(null,context);
            Method saveNote=method(notes,"save",long.class,String.class,String.class,String.class,String.class,String.class,String.class);
            saveNote.invoke(notes,0L,"",noteA,"把好想法记录下来",folderA,token,UUID.randomUUID().toString());
            saveNote.invoke(notes,0L,"",noteB,"那些值得慢慢看的内容",folderB,token,UUID.randomUUID().toString());
            saveNote.invoke(notes,0L,"",noteLong,"灵感与素材清单",longFolder,token,UUID.randomUUID().toString());
            Method saveWeb=method(bookmarks,"save",long.class,String.class,String.class,String.class,String.class,String.class,String.class);
            saveWeb.invoke(bookmarks,0L,"","https://design.local/"+token,webA,folderA,token,"");
            prefs.edit().putInt("style",1).putInt("theme",0).commit();
            Class<?> screen=loader.loadClass("app.moji.vault.KnowledgeActivity");
            current=startActivitySync(new Intent(context,screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Activity activity=current;
            until(()->activity.hasWindowFocus()&&visible(noteA)&&visible(noteB)&&visible(webA)&&visible(noteLong),"knowledge records did not appear");
            withinScreen("内容类型：全部",activity); withinScreen("内容类型：笔记",activity); withinScreen("内容类型：网页",activity);
            withinScreen("文件夹筛选，当前全部文件夹",activity); capture(context,"knowledge-filters-dark.png");
            if(layoutOnly){
                expect(activity.getResources().getConfiguration().fontScale>=1.35f,"large font setting was not applied");
                Rect tabBounds=new Rect(),folderBounds=new Rect();
                find("内容类型：全部",true).getBoundsInScreen(tabBounds);
                find("文件夹筛选，当前全部文件夹",true).getBoundsInScreen(folderBounds);
                expect(folderBounds.top>=tabBounds.bottom,"large-font controls overlapped");
                capture(context,"knowledge-filters-large-font.png");
                click("文件夹筛选，当前全部文件夹"); click(longFolder);
                until(()->longFolder.equals(field(activity,"folder").get(activity))&&visible(noteLong),"large-font folder filter did not work");
                withinScreen("文件夹筛选，当前"+longFolder,activity);
                success=true;out.putString("result","PASS: large-font filter layout and folder selection");return;
            }
            Object originalRoot=field(activity,"root").get(activity),originalContent=field(activity,"content").get(activity);
            search(token);
            until(()->token.equals(field(activity,"query").get(activity)),"search query did not update");
            click("内容类型：笔记");
            until(()->field(activity,"filter").getInt(activity)==1&&visible(noteA)&&visible(noteB)&&visible(noteLong)&&!visible(webA),"note filter returned the wrong records");
            main(()->expect(field(activity,"root").get(activity)==originalRoot&&field(activity,"content").get(activity)==originalContent,
                "changing type recreated the page"));
            expect(token.equals(field(activity,"query").get(activity)),"changing type lost the search query");
            click("文件夹筛选，当前全部文件夹"); click(folderA);
            until(()->folderA.equals(field(activity,"folder").get(activity))&&visible(noteA)&&!visible(noteB)&&!visible(webA),"folder and note filters did not combine");
            clickContaining(noteA);
            until(()->field(activity,"page").getInt(activity)==1,"note detail did not open");
            main(()->{
                activity.onBackPressed();
                Object controls=field(activity,"filterControls").get(activity);
                expect(controls!=null&&folderA.equals(method(controls,"getSelectedFolder").invoke(controls))&&field(activity,"filter").getInt(activity)==1,
                    "returning from a note lost the selected filters");
            });
            until(()->visible(noteA)&&!visible(noteB)&&!visible(webA),"filtered records did not return after opening a note");
            click("内容类型：网页");
            until(()->field(activity,"filter").getInt(activity)==2&&folderA.equals(field(activity,"folder").get(activity))&&visible(webA)&&!visible(noteA),"web filter lost the selected folder");
            click("内容类型：全部");
            until(()->visible(noteA)&&visible(webA)&&!visible(noteB),"all types did not preserve the folder filter");
            click("文件夹筛选，当前"+folderA); click("全部文件夹");
            until(()->"".equals(field(activity,"folder").get(activity))&&visible(noteA)&&visible(noteB)&&visible(webA)&&visible(noteLong),"clearing the folder did not restore all records");
            click("文件夹筛选，当前全部文件夹");
            until(()->find(longFolder,true)!=null,"long folder not visible in the menu");
            Rect folderBounds=new Rect(); find(longFolder,true).getBoundsInScreen(folderBounds);
            expect(folderBounds.height()>=70*activity.getResources().getDisplayMetrics().density,"long folder name was truncated in the menu");
            click(longFolder);
            until(()->longFolder.equals(field(activity,"folder").get(activity))&&visible(noteLong)&&!visible(noteA),"long folder name could not be selected");
            withinScreen("文件夹筛选，当前"+longFolder,activity);
            click("文件夹筛选，当前"+longFolder); click("全部文件夹");
            until(()->"".equals(field(activity,"folder").get(activity))&&visible(noteA)&&visible(webA),"long folder filter could not be cleared");
            main(activity::finish); current=null;
            prefs.edit().putInt("style",2).putInt("theme",1).commit();
            current=startActivitySync(new Intent(context,screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Activity light=current;
            until(()->light.hasWindowFocus()&&visible(noteA),"light theme did not load");
            withinScreen("内容类型：全部",light); withinScreen("内容类型：网页",light);
            withinScreen("文件夹筛选，当前全部文件夹",light); capture(context,"knowledge-filters-light.png");
            click("内容类型：网页");
            until(()->field(light,"filter").getInt(light)==2&&visible(webA)&&!visible(noteA),"light theme filter did not work");
            success=true; out.putString("result","PASS: type and folder filters, search retention, themes and accessible controls");
        } catch(Throwable failure) {
            java.io.StringWriter trace=new java.io.StringWriter(); failure.printStackTrace(new java.io.PrintWriter(trace)); out.putString("result","FAIL: "+trace);
        } finally {
            if(current!=null){Activity done=current;runOnMainSync(done::finish);}
            try{if(notes!=null)removeFixture(notes,token);if(bookmarks!=null)removeFixture(bookmarks,token);}catch(Exception ignored){}
            SharedPreferences.Editor restore=prefs.edit(); if(hadStyle)restore.putInt("style",oldStyle);else restore.remove("style");
            if(hadTheme)restore.putInt("theme",oldTheme);else restore.remove("theme"); restore.commit();
            finish(success?0:1,out);
        }
    }
}
