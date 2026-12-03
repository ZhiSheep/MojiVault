package app.moji.vault;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All access-mode changes are explicit. Existing human-protected vaults keep their mode. */
public final class VaultAccessSettingsActivity extends MojiActivity {
    private enum Page { SUMMARY, ENABLE, CHANGE, DISABLE }
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Page page=Page.SUMMARY;
    private volatile boolean busy;
    private boolean started,formDirty;

    @Override protected void onCreate(Bundle state) {
        SecurityWindow.apply(this,getWindow());
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    @Override protected void onStart() {
        SecurityWindow.apply(this,getWindow());super.onStart();
        started=true;
        if(busy)progress(); else summary();
    }

    @Override protected void onStop() {
        started=false;
        setContentView(new FrameLayout(this));
        super.onStop();
    }

    @Override protected void onDestroy() {io.shutdown();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.remove("android:viewHierarchyState");
    }
    @Override public void onBackPressed() {
        if(page==Page.SUMMARY || busy){super.onBackPressed();return;}
        if(formDirty)VaultUi.show(VaultUi.dialog(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->summary()));else summary();
    }

    private void show(View view) {
        FrameLayout root=new FrameLayout(this);root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        root.setSaveFromParentEnabled(false);root.addView(view,new FrameLayout.LayoutParams(-1,-1));Ui.window(this,root);
    }

    private void summary() {
        formDirty=false;page=Page.SUMMARY;
        boolean auto=VaultStore.isAuto(this);
        show(VaultAccessCompose.summary(this,auto,()->form(Page.ENABLE,null),()->form(Page.CHANGE,null),()->form(Page.DISABLE,null)));
    }

    private void form(Page requested,String error) {
        page=requested;formDirty=false;
        final boolean disable=requested==Page.DISABLE;
        int mode=requested==Page.ENABLE?0:requested==Page.CHANGE?1:2;
        show(VaultAccessCompose.form(this,mode,error,()->formDirty=true,(previous,newPassword)->{
            if(busy){Arrays.fill(previous,'\0');Arrays.fill(newPassword,'\0');return;}
            busy=true;progress();
            io.execute(()->{
                String failure=null;
                try {
                    if(disable)VaultStore.removePassword(this,previous);
                    else VaultStore.setPassword(this,previous,newPassword);
                } catch(Exception e) {
                    String detail=e.getMessage();
                    failure=detail!=null && detail.matches(".*[\\p{IsHan}].*")?detail:"未能保存访问设置，请重试";
                } finally {
                    Arrays.fill(previous,'\0');Arrays.fill(newPassword,'\0');
                }
                String result=failure;
                runOnUiThread(()->{
                    busy=false;
                    if(!started||isFinishing()||isDestroyed())return;
                    if(result!=null)form(requested,result);
                    else {summary();Toast.makeText(this,"已更新密码库访问方式",Toast.LENGTH_SHORT).show();}
                });
            });
        }));
    }

    private void progress() {show(VaultAccessCompose.progress(this));}
}
