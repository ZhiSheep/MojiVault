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
    private LinearLayout content;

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
        content=null;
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

    private void screen(String title,Runnable back) {
        content=Ui.screen(this,title,back);
        content.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        content.setSaveFromParentEnabled(false);
    }

    private void summary() {
        formDirty=false;page=Page.SUMMARY;
        screen("密码库访问",this::finish);
        boolean auto=VaultStore.isAuto(this);
        LinearLayout hero=Ui.card(this);
        Ui.add(content,hero,4);
        TextView eyebrow=Ui.label(this,"当前访问方式",13,true);
        eyebrow.setTextColor(Ui.accent(this));Ui.add(hero,eyebrow,1);
        Ui.add(hero,Ui.label(this,auto?"直接打开":"主密码验证",31,true),8);
        Ui.add(hero,Ui.muted(this,auto?"使用本机密钥加密。在这台设备上，打开密码库即可查看账号。":"每次进入密码库都需要主密码；切到后台时会锁定。"),8);
        if(auto) {
            Ui.add(content,Ui.button(this,"开启主密码验证",true,()->form(Page.ENABLE,null)),18);
        } else {
            Ui.add(content,Ui.button(this,"更改主密码",true,()->form(Page.CHANGE,null)),18);
            Ui.add(content,Ui.button(this,"关闭主密码验证",false,()->form(Page.DISABLE,null)),8);
        }
        Ui.add(content,Ui.label(this,"备份的口令",17,true),24);
        Ui.add(content,Ui.muted(this,auto?"导出或上传备份时，可为文件单独设置口令。换设备恢复时需要它。":"新备份使用当前主密码。之前导出的备份仍使用当时的口令。"),6);
    }

    private EditText password(LinearLayout card,String label) {
        TextView title=Ui.label(this,label,14,true);Ui.add(card,title,13);
        EditText input=Ui.field(this,label);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD
                |InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1024)});
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setSaveEnabled(false);input.setId(View.generateViewId());title.setLabelFor(input.getId());
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
        Ui.add(card,input,5);
        return input;
    }

    private void markDirty(EditText field){if(field==null)return;field.addTextChangedListener(new android.text.TextWatcher(){
        public void beforeTextChanged(CharSequence text,int start,int count,int after){}
        public void onTextChanged(CharSequence text,int start,int before,int count){formDirty=true;}
        public void afterTextChanged(Editable text){}
    });}

    private static char[] collect(EditText field) {
        if(field==null) return new char[0];
        Editable text=field.getText();
        char[] value=new char[text.length()];
        text.getChars(0,text.length(),value,0);
        return value;
    }

    private void form(Page requested,String error) {
        page=requested;formDirty=false;
        boolean disable=page==Page.DISABLE;
        String title=disable?"关闭主密码验证":page==Page.CHANGE?"更改主密码":"开启主密码验证";
        screen(title,this::summary);
        LinearLayout card=Ui.card(this);Ui.add(content,card,4);
        Ui.add(card,Ui.label(this,disable?"改为直接打开":"设置主密码",23,true),1);
        Ui.add(card,Ui.muted(this,disable?"验证当前主密码后，任何能打开本应用的人都可以查看密码库。":"请记住新主密码。它用于打开本机密码库并恢复今后生成的备份。"),7);
        EditText current=page==Page.ENABLE?null:password(card,"当前主密码");
        EditText next=disable?null:password(card,"新主密码（至少 8 个字符）");
        EditText confirm=disable?null:password(card,"确认新主密码");
        markDirty(current);markDirty(next);markDirty(confirm);
        if(error!=null) {
            TextView note=Ui.label(this,error,14,true);
            note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            Ui.add(card,note,11);
        }
        Button save=Ui.button(this,disable?"验证并关闭":"保存主密码",true,()->{
            if(busy)return;
            if(current!=null && current.length()==0){current.setError("请输入当前主密码");return;}
            if(next!=null && next.length()<8){next.setError("请至少输入 8 个字符");return;}
            char[] newPassword=collect(next);
            char[] repeated=collect(confirm);
            boolean same=Arrays.equals(newPassword,repeated);Arrays.fill(repeated,'\0');
            if(!same){Arrays.fill(newPassword,'\0');confirm.setError("两次输入的主密码不同");return;}
            char[] previous=collect(current);
            if(current!=null)current.setText("");
            if(next!=null)next.setText("");
            if(confirm!=null)confirm.setText("");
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
        });
        Ui.add(content,save,14);
        EditText last=disable?current:confirm;
        last.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        last.setOnEditorActionListener((v,a,event)->{
            if(a==EditorInfo.IME_ACTION_DONE){save.performClick();return true;}return false;
        });
    }

    private void progress() {
        screen("密码库访问",this::finish);
        Ui.add(content,new ProgressBar(this),30);
        TextView status=Ui.muted(this,"正在更新加密设置…");
        status.setGravity(Gravity.CENTER);Ui.add(content,status,8);
    }
}
