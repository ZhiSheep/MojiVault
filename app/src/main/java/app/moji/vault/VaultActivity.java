package app.moji.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Size;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

import java.security.GeneralSecurityException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class VaultActivity extends MojiActivity {
    private enum Page { GATE, LIBRARY, HISTORY, ACCOUNT, EDIT, VERSIONS }
    private static final int CAPTURE=723;
    private static final int PASS=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private VaultStore.Session session;
    private List<VaultStore.Account> accounts=new ArrayList<>();
    private Page page=Page.GATE,accountFrom=Page.LIBRARY,versionFrom=Page.ACCOUNT,editFrom=Page.LIBRARY;
    private LinearLayout content;
    private String startAction="",query="",historyQuery="",scope="",accountId="";
    private boolean started;
    private String pendingLookup="";
    private boolean secretSearch,nearSearch,favorites,waitingOcr,working,editDirty;
    private int versionFilter,sourceFilter,timeFilter;
    private volatile int historyRevision;
    private int generation,selected,against,visibleCount=60;
    private String viewTab="timeline";
    private OcrActivity.Result capture;
    private Uri incoming;
    private AlertDialog dialog;

    @Override protected void onCreate(Bundle state) {
        SecurityWindow.apply(this,getWindow());
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state==null) {
            Intent intent=getIntent();
            startAction=intent.getStringExtra("startAction");
            if(startAction==null)startAction="";
            if("lookup".equals(startAction)){
                String value=intent.getStringExtra("lookupQuery");
                if(value!=null){value=value.trim();pendingLookup=value.substring(0,Math.min(160,value.length()));}
                intent.removeExtra("lookupQuery");
            }
            if(Intent.ACTION_SEND.equals(intent.getAction())) {
                Uri uri=intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if(uri==null&&intent.getClipData()!=null&&intent.getClipData().getItemCount()>0)
                    uri=intent.getClipData().getItemAt(0).getUri();
                if(uri!=null&&"content".equals(uri.getScheme())){incoming=uri;startAction="import";}
            }
        }else waitingOcr=state.getBoolean("waitingOcr");
    }

    @Override protected void onStart(){
        SecurityWindow.apply(this,getWindow());super.onStart();started=true;
        if(session==null)enterVault();
    }

    private void enterVault() {
        if(!started||working||session!=null)return;
        if("import".equals(startAction)||waitingOcr) {
            screen(Page.GATE,"截图导入",this::finish);
            if(!waitingOcr){
                startAction="";
                content.post(()->{if(started&&!isFinishing()&&!waitingOcr)openOcr();});
            }
        } else if(VaultStore.isAuto(this)) openSession(null);
        else gate(null);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.remove("android:viewHierarchyState");
        state.putBoolean("waitingOcr",waitingOcr);
    }

    @Override protected void onStop() {
        super.onStop();started=false;forget();
        if(dialog!=null){dialog.dismiss();dialog=null;}
        // Remove text and editable fields before allowing an activity to remain stopped.
        setContentView(new FrameLayout(this));
        content=null;
    }

    @Override protected void onDestroy() {forget();io.shutdown();super.onDestroy();}

    private void forget() {
        generation++;historyRevision++;working=false;
        if(session!=null)session.close();session=null;
        capture=null;accounts=new ArrayList<>();query="";historyQuery="";scope="";accountId="";
        secretSearch=false;nearSearch=false;versionFilter=sourceFilter=timeFilter=0;favorites=false;editDirty=false;selected=0;against=0;visibleCount=60;
    }

    private void screen(Page next,String title,Runnable back){
        historyRevision++;page=next;
        boolean overview=next==Page.LIBRARY||(next==Page.HISTORY&&scope.isEmpty());
        content=Ui.screen(this,title,back,overview?bar->{
            LinearLayout actions=HeaderChip.group(this);
            if(session!=null&&!session.auto)HeaderChip.action(actions,"lock","立即锁定",()->{forget();gate(null);});
            ToolIcon more=HeaderChip.action(actions,"ellipsis","密码库更多操作",()->{});
            more.setOnClickListener(v->{
                GlassMenu menu=new GlassMenu(this,more,Ui.scrollLayer(content));
                menu.item("backup","备份与恢复",()->startActivity(new Intent(this,BackupActivity.class)))
                    .item("settings","密码库设置",()->startActivity(new Intent(this,VaultAccessSettingsActivity.class)));
                menu.show();
            });
            bar.addView(actions,new LinearLayout.LayoutParams(-2,Ui.dp(this,48)));
        }:null);
        content.setSaveFromParentEnabled(false);
        content.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    }
    private void add(LinearLayout parent,View v,int top){Ui.add(parent,v,top);}
    private Button button(String text,boolean primary,Runnable action){return Ui.button(this,text,primary,action);}
    private LinearLayout card(LinearLayout parent,int top){LinearLayout c=Ui.card(this);add(parent,c,top);return c;}
    private TextView head(LinearLayout parent,String title,int size){TextView t=Ui.label(this,title,size,true);add(parent,t,0);return t;}
    private void note(LinearLayout parent,String text,int top){if(!text.isEmpty())add(parent,Ui.muted(this,text),top);}
    private EditText field(LinearLayout parent,String label,String hint,int type,String value,int max){
        TextView title=Ui.label(this,label,14,true);add(parent,title,12);
        EditText e=Ui.field(this,hint);e.setId(View.generateViewId());title.setLabelFor(e.getId());
        e.setSingleLine(true);e.setInputType(type);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setSaveEnabled(false);e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
        if(value!=null)e.setText(value);add(parent,e,4);return e;
    }
    private LinearLayout actions(LinearLayout parent,int top){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);add(parent,row,top);return row;}
    private void action(LinearLayout row,String text,boolean selected,Runnable run) {
        Button b=button(text,selected,run);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(Ui.dp(this,3),0,Ui.dp(this,3),0);
        b.setTextSize(14);b.setSelected(selected);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        if(row.getChildCount()>0)lp.leftMargin=Ui.dp(this,6);row.addView(b,lp);
    }
    private void say(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void message(LinearLayout parent,String s){TextView t=Ui.label(this,s,14,false);t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(parent,t,8);}
    private String failure(Exception e){
        if(e instanceof java.io.IOException||e instanceof GeneralSecurityException) {
            String m=e.getMessage();
            if(m!=null&&m.matches(".*[\\p{IsHan}].*"))return m;
        }
        return "操作未完成，请检查设备存储后重试";
    }
    private String stamp(long at){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(at));}
    private VaultStore.Account account(){for(VaultStore.Account a:accounts)if(a.id.equals(accountId))return a;return null;}
    private static char[] chars(EditText input){Editable e=input.getText();char[] out=new char[e.length()];e.getChars(0,e.length(),out,0);return out;}

    private void gate(String error) {
        screen(Page.GATE,"密码库",this::finish);
        LinearLayout c=card(content,8);
        boolean automatic=VaultStore.isAuto(this);
        if(automatic) {
            head(c,"暂时无法打开密码库",23);
            note(c,error==null?"请重试。":error,8);
            add(c,button("重试",true,this::enterVault),14);
        } else {
            head(c,"解锁密码库",23);
            note(c,"输入主密码，查看账号和历史版本。",8);
            if(capture!=null)note(c,"截图已经识别。解锁后可核对并保存。",10);
            EditText pass=field(c,"主密码","输入主密码",PASS,"",1024);
            if(error!=null)message(c,error);
            Button confirm=button("解锁",true,()->{
                if(working)return;
                if(pass.length()==0){pass.setError("请输入主密码");return;}
                char[] password=chars(pass);pass.setText("");openSession(password);
            });
            add(c,confirm,15);
            pass.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
            pass.setOnEditorActionListener((v,a,event)->{if(a==EditorInfo.IME_ACTION_DONE){confirm.performClick();return true;}return false;});
        }
        add(content,button("备份与恢复",false,()->startActivity(new Intent(this,BackupActivity.class))),14);
    }

    private void openSession(char[] password) {
        int epoch=generation;working=true;
        screen(Page.GATE,"密码库",this::finish);
        ProgressBar spinner=new ProgressBar(this);add(content,spinner,30);
        note(content,password==null?"正在打开…":"正在解锁…",8);
        io.execute(()->{
            VaultStore.Session unlocked=null;
            try {
                unlocked=password==null?VaultStore.openAuto(this):VaultStore.unlock(this,password);
                List<VaultStore.Account> rows=VaultStore.list(this,unlocked);
                VaultStore.Session ready=unlocked;main.post(()->{
                    if(epoch!=generation||isDestroyed()||isFinishing()){ready.close();return;}
                    working=false;session=ready;accounts=rows;
                    String requested=startAction;startAction="";
                    if(capture!=null)editor(null,true);
                    else if("add".equals(requested))editor(null,false);
                    else if("history".equals(requested))history();
                    else {
                        if("lookup".equals(requested)){query=pendingLookup;pendingLookup="";}
                        library();
                    }
                });
            } catch(Exception error){
                if(unlocked!=null)unlocked.close();
                main.post(()->{if(epoch==generation&&!isFinishing()){working=false;gate(failure(error));}});
            } finally {if(password!=null)Arrays.fill(password,'\0');}
        });
    }

    private interface Change {String write(VaultStore.Session open)throws Exception;}
    private interface After {void run(String id);}
    private void change(Change change,After done) {
        if(working||session==null)return;working=true;
        int epoch=generation;VaultStore.Session open=session;
        io.execute(()->{
            try{
                String id=change.write(open);
                List<VaultStore.Account> rows=VaultStore.list(this,open);
                main.post(()->{if(epoch==generation&&!isFinishing()){working=false;accounts=rows;done.run(id);}});
            }catch(Exception e){main.post(()->{if(epoch==generation&&!isFinishing()){working=false;say(failure(e));}});}
        });
    }
    private void openOcr() {
        if(working||waitingOcr)return;waitingOcr=true;
        Intent i=new Intent(this,OcrActivity.class);
        if(incoming!=null){
            i.setData(incoming);
            int grants=getIntent().getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            i.addFlags(grants);incoming=null;
        }
        try{startActivityForResult(i,CAPTURE);}catch(RuntimeException e){waitingOcr=false;say("无法打开图片选择器");enterVault();}
    }
    @Override protected void onActivityResult(int req,int result,Intent data) {
        super.onActivityResult(req,result,data);
        if(ScreenshotCleanup.onActivityResult(this,req,result))return;
        if(req!=CAPTURE)return;
        waitingOcr=false;
        if(result==OcrActivity.RESULT_MANUAL) {
            startAction="add";
            if(session!=null){startAction="";editor(null,false);}
            else enterVault();
            return;
        }
        if(result==RESULT_OK&&data!=null){
            capture=OcrActivity.takeResult(data);
            if(capture==null)say("识别结果已过期，请重新选择截图");
        }
        if(session!=null){if(capture!=null)editor(null,true);}
        else enterVault();
    }

    private int libraryOffset,historyOffset;
    private ScrollView pageScroll(){
        View view=content;
        while(view!=null && !(view instanceof ScrollView))
            view=view.getParent() instanceof View?(View)view.getParent():null;
        return (ScrollView)view;
    }
    private void restoreScroll(int y){
        ScrollView scroll=pageScroll();
        if(scroll!=null && y>0)scroll.post(()->scroll.scrollTo(0,y));
    }
    private void vaultNav(int selected){
        VaultUi.nav(content,selected,()->{if(page!=Page.LIBRARY)library();},()->{
            if(page!=Page.HISTORY){scope="";visibleCount=60;historyOffset=0;history();}
        });
    }
    private void library(){
        screen(Page.LIBRARY,"密码库",this::finish);Ui.pad(content,18,14,18,104);vaultNav(0);
        int totalStars=0;for(VaultStore.Account account:accounts)if(account.favorite)totalStars++;
        LinearLayout summary=Ui.row(this);TextView count=Ui.muted(this,accounts.size()+" 个账号  ·  "+totalStars+" 个星标");VaultUi.flex(summary,count);
        add(content,summary,12);
        EditText filter=searchBox("搜索账号",query,false);filter.setContentDescription("搜索名称或账号");
        LinearLayout starFilter=HeaderChip.create(this,"star","星标",false,favorites?"显示全部账号":"只显示星标账号");
        if(favorites)starFilter.setBackground(Glass.control(this,Ui.tint(this),22));else Ui.interactive(starFilter,android.graphics.Color.TRANSPARENT,22);
        starFilter.setSelected(favorites);starFilter.setStateDescription(favorites?"筛选已开启":"筛选已关闭");
        starFilter.setOnClickListener(v->{favorites=!favorites;visibleCount=60;libraryOffset=0;library();});
        ((LinearLayout)filter.getParent()).addView(starFilter,new LinearLayout.LayoutParams(-2,Ui.dp(this,48)));
        LinearLayout list=Ui.column(this);add(content,list,12);
        FrameLayout root=Ui.screenRoot(this);View source=Ui.scrollLayer(content);
        if(root!=null)FloatingAdd.attach(this,root,source,"添加账号",anchor->new GlassMenu(this,anchor,source).title("添加账号")
            .item("key-round","手动添加",()->editor(null,false)).item("scan","截图导入",this::openOcr).show());
        Runnable render=()->{
            list.removeAllViews();
            List<Hit> found=new ArrayList<>();
            for(VaultStore.Account account:accounts){
                if(favorites&&!account.favorite)continue;
                int rank=VaultSearch.identity(query,account);if(rank>0)found.add(new Hit(account,0,rank));
            }
            found.sort(Comparator.<Hit>comparingInt(hit->hit.rank).reversed().thenComparing((x,y)->Long.compare(y.a.versions.get(0).at,x.a.versions.get(0).at)));
            if(found.isEmpty())empty(list,accounts.isEmpty()?"还没有账号":favorites&&query.isEmpty()?"还没有星标账号":"没有找到匹配账号",
                    accounts.isEmpty()?"点击右下角添加账号或导入截图。":favorites&&query.isEmpty()?"点击账号右侧的星形即可收藏。":"试试服务名或账号，也可以输入近似拼写。");
            int limit=Math.min(visibleCount,found.size());
            if(limit>0){
                LinearLayout group=VaultUi.shell(this);Ui.pad(group,5,3,5,3);add(list,group,0);
                for(int i=0;i<limit;i++){
                    VaultStore.Account account=found.get(i).a;if(i>0)VaultUi.line(group,59);
                    LinearLayout row=Ui.row(this);Ui.pad(row,8,9,4,9);Ui.interactive(row,0,14);row.setMinimumHeight(Ui.dp(this,62));add(group,row,0);
                    VaultUi.flex(row,VaultUi.identity(this,account.service,account.user,39));
                    View star=VaultUi.favorite(this,account.favorite,account.service,false);
                    star.setOnClickListener(v->{ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();
                        change(open->{VaultStore.favorite(this,open,account.id,!account.favorite);return account.id;},id->library());});VaultUi.square(row,star,44);
                    clickable(row,()->{ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();accountId=account.id;accountFrom=Page.LIBRARY;detail();});
                }
            }
            if(found.size()>limit)add(list,button("加载更多",false,()->{ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();visibleCount+=60;library();}),8);
        };
        watch(filter,()->{query=filter.getText().toString();visibleCount=60;libraryOffset=0;render.run();});render.run();restoreScroll(libraryOffset);
    }
    private void empty(LinearLayout host,String title,String description){
        LinearLayout box=card(host,7);head(box,title,17);note(box,description,6);
    }
    private EditText searchBox(String hint,String term,boolean secret){
        LinearLayout row=Ui.row(this);Ui.pad(row,12,0,8,0);row.setBackground(Glass.surface(this,Ui.raised(this),22));add(content,row,10);
        VaultUi.square(row,VaultUi.icon(this,"search",18,false),23);
        EditText edit=Ui.field(this,hint);edit.setBackgroundColor(0);Ui.pad(edit,9,6,6,6);edit.setSingleLine(true);
        edit.setInputType(secret?PASS:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if(secret)edit.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        edit.setSaveEnabled(false);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        edit.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_SEARCH);edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setText(term);VaultUi.flex(row,edit);return edit;
    }

    private void watch(EditText input,Runnable fn){
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){fn.run();}
            public void afterTextChanged(Editable s){}
        });
    }
    private void clickable(View view,Runnable action){view.setFocusable(true);view.setOnClickListener(v->action.run());}

    private void editor(VaultStore.Account existing,boolean screenshot) {
        screen(Page.EDIT,screenshot?"核对截图":existing==null?"添加账号":"更新密码",this::backEdit);
        editFrom=existing==null?Page.LIBRARY:Page.ACCOUNT;
        OcrActivity.Result sample=screenshot?capture:null;editDirty=sample!=null;
        if(sample!=null && sample.source!=null)thumbnail(content,sample.source);
        if(existing!=null)add(content,VaultUi.identity(this,existing.service,existing.user,48),8);
        VaultUi.section(content,sample!=null?"识别结果":existing==null?"账号信息":"新版本","",16);
        if(sample!=null)note(content,sample.service.isEmpty()&&sample.user.isEmpty()&&sample.password.isEmpty()?
                "识别到了文字，但没有找到明确的账号字段。请对照原截图填写。":sample.password.isEmpty()?
                "密码未能识别，请对照原截图填写。":"核对识别内容，再保存到密码库。",7);
        LinearLayout form=Ui.column(this);add(content,form,2);
        EditText service=existing!=null?null:field(form,"服务名称","例如 GitHub",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                sample==null?"":sample.service,240);
        EditText user=existing!=null?null:field(form,"账号","用户名或邮箱",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                sample==null?"":sample.user,500);
        TextView label=Ui.label(this,existing!=null?"新密码":"密码",14,true);add(form,label,12);
        LinearLayout passwordRow=Ui.row(this);passwordRow.setBackground(Ui.shape(this,Ui.raised(this),13));add(form,passwordRow,4);
        EditText pass=Ui.field(this,"输入或核对密码");pass.setBackgroundColor(0);pass.setId(View.generateViewId());label.setLabelFor(pass.getId());
        pass.setSingleLine(true);pass.setInputType(PASS);pass.setSaveEnabled(false);pass.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        pass.setFilters(new InputFilter[]{new InputFilter.LengthFilter(VaultStore.MAX_PASSWORD)});
        pass.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        if(sample!=null)pass.setText(sample.password);
        if(service!=null)watch(service,()->editDirty=true);if(user!=null)watch(user,()->editDirty=true);watch(pass,()->editDirty=true);
        VaultUi.flex(passwordRow,pass);
        View eye=VaultUi.actionIcon(this,"eye","显示密码",()->{});
        eye.setOnClickListener(v->{
            int start=pass.getSelectionStart(),end=pass.getSelectionEnd();boolean show=pass.getTransformationMethod()!=null;
            pass.setTransformationMethod(show?null:android.text.method.PasswordTransformationMethod.getInstance());
            if(start>=0&&end>=0)pass.setSelection(Math.min(start,pass.length()),Math.min(end,pass.length()));
            eye.setContentDescription(show?"隐藏密码":"显示密码");eye.setSelected(show);
        });VaultUi.square(passwordRow,eye,48);
        if(existing!=null)note(form,"保存后，当前密码将保留在此账号的历史版本中。",10);
        else {
            java.util.HashSet<String> known=new java.util.HashSet<>();
            for(VaultStore.Account a:accounts)known.add(VaultStore.identity(a.service,a.user));
            TextView status=Ui.muted(this,"已匹配已有账号，更新后会保留原密码。");add(form,status,10);
            Runnable match=()->status.setVisibility(known.contains(VaultStore.identity(service.getText().toString(),user.getText().toString()))?View.VISIBLE:View.GONE);
            watch(service,match);watch(user,match);match.run();
        }
        Switch remove=new Switch(this);
        if(sample!=null) {
            LinearLayout row=Ui.row(this);Ui.pad(row,16,12,16,12);row.setBackground(Glass.surface(this,Ui.surface(this),18));add(content,row,18);
            LinearLayout copy=Ui.column(this);head(copy,"保存后询问删除原截图",15);note(copy,"保存成功后，再确认是否清理原图。",4);VaultUi.flex(row,copy);
            remove.setContentDescription("保存后询问删除原截图");VaultUi.space(row,8);row.addView(remove);
            remove.setOnCheckedChangeListener((button,checked)->editDirty=true);row.setOnClickListener(v->remove.toggle());
        }
        Button save=button("保存",true,()->{
            String serviceName=existing==null?service.getText().toString().trim():existing.service;
            String username=existing==null?user.getText().toString().trim():existing.user,password=pass.getText().toString();
            if(service!=null&&serviceName.isEmpty()){service.setError("请填写服务名称");service.requestFocus();return;}
            if(password.isEmpty()){pass.setError("请填写密码");pass.requestFocus();return;}
            Uri cleanup=sample!=null&&remove.isChecked()?sample.source:null;
            change(open->VaultStore.save(this,open,existing==null?null:existing.id,serviceName,username,password,sample!=null?"截图导入":existing!=null?"手动更新":"手动录入"),id->{
                capture=null;editDirty=false;accountId=id;accountFrom=Page.LIBRARY;detail();say("已保存");
                if(cleanup!=null)ScreenshotCleanup.offer(this,cleanup);
            });
        });
        add(content,save,18);
        pass.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_DONE){save.performClick();return true;}return false;});
    }

    private void thumbnail(LinearLayout parent,Uri uri) {
        LinearLayout group=VaultUi.shell(this);add(parent,group,4);
        LinearLayout row=Ui.row(this);Ui.pad(row,13,4,10,4);add(group,row,0);
        VaultUi.square(row,VaultUi.icon(this,"scan",17,true),32);VaultUi.space(row,10);
        VaultUi.flex(row,Ui.label(this,"原截图",15,true));
        TextView button=VaultUi.textAction(this,"查看原截图",()->{});row.addView(button);
        ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setMaxHeight(Ui.dp(this,260));image.setVisibility(View.GONE);
        image.setContentDescription("待核对的截图");Ui.pad(image,8,0,8,10);add(group,image,0);
        button.setOnClickListener(v->{
            if(image.getVisibility()==View.VISIBLE){image.setVisibility(View.GONE);image.setImageDrawable(null);button.setText("查看原截图");return;}
            int epoch=generation;button.setEnabled(false);button.setText("正在打开…");
            io.execute(()->{
                Bitmap bitmap=null;
                try{bitmap=getContentResolver().loadThumbnail(uri,new Size(900,900),null);}catch(Exception ignored){}
                if(bitmap==null)try{
                    bitmap=android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        if(w<=0||h<=0||Math.max(w,h)>32000||(long)w*h>160_000_000L)throw new IllegalArgumentException();
                        double scale=Math.min(1,1000d/Math.max(w,h));
                        decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                }catch(Exception|OutOfMemoryError ignored){}
                Bitmap result=bitmap;
                main.post(()->{
                    if(epoch!=generation||!image.isAttachedToWindow()){if(result!=null)result.recycle();return;}
                    button.setEnabled(true);
                    if(result==null){button.setText("查看原截图");say("图片来源暂时无法提供预览");return;}
                    image.setImageBitmap(result);image.setVisibility(View.VISIBLE);button.setText("收起原截图");
                });
            });
        });
    }
    private void backEdit(){
        if(working)return;
        if(editDirty){dialog=VaultUi.show(VaultUi.dialog(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null)
                .setPositiveButton("放弃",(d,w)->leaveEditor()));}else leaveEditor();
    }
    private void leaveEditor(){editDirty=false;capture=null;if(editFrom==Page.ACCOUNT&&account()!=null)detail();else library();}
    private void detail(){
        VaultStore.Account a=account();if(a==null){library();return;}
        screen(Page.ACCOUNT,"账号详情",this::backAccount);
        LinearLayout title=Ui.row(this);add(content,title,8);VaultUi.flex(title,VaultUi.identity(this,a.service,a.user,50));
        View star=VaultUi.favorite(this,a.favorite,"",true);VaultUi.square(title,star,46);
        star.setOnClickListener(v->change(s->{VaultStore.favorite(this,s,a.id,!a.favorite);return a.id;},id->detail()));
        LinearLayout c=card(content,20);VaultStore.Version current=a.versions.get(0);
        LinearLayout currentHead=Ui.row(this);VaultUi.flex(currentHead,Ui.label(this,"当前密码",17,true));currentHead.addView(VaultUi.chip(this,current.source));add(c,currentHead,0);
        secret(c,current,null);note(c,stamp(current.at),7);
        add(content,button("更新密码",true,()->editor(a,false)),13);
        VaultUi.section(content,"历史记录",a.versions.size()+" 个版本",23);
        LinearLayout links=VaultUi.shell(this);add(content,links,9);
        menuRow(links,"history","版本记录","浏览时间线，查看每次变更",()->openVersion(a,0,Page.ACCOUNT,"timeline"));
        VaultUi.line(links,59);menuRow(links,"search","查找此账号的历史","可按密码片段查找",()->{scope=a.id;historyQuery="";secretSearch=false;visibleCount=60;historyOffset=0;history();});
        TextView remove=VaultUi.textAction(this,"移除账号",()->{
            dialog=VaultUi.show(VaultUi.dialog(this).setTitle("移除这个账号？").setMessage(a.service+" 的本机记录和全部历史版本都会移除。")
                .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->change(s->{VaultStore.remove(this,s,a.id);return "";},id->{accountId="";library();})));
        });remove.setTextColor(Ui.mutedColor(this));add(content,remove,14);
    }
    private void menuRow(LinearLayout host,String glyph,String heading,String caption,Runnable run){
        LinearLayout row=Ui.row(this);Ui.pad(row,14,12,14,12);Ui.interactive(row,0,13);
        VaultUi.square(row,VaultUi.icon(this,glyph,18,true),33);VaultUi.space(row,11);LinearLayout texts=Ui.column(this);
        head(texts,heading,16);if(!caption.isEmpty())note(texts,caption,4);VaultUi.flex(row,texts);
        VaultUi.chevron(row,false);clickable(row,run);add(host,row,0);
    }
    private void backAccount(){if(accountFrom==Page.HISTORY)history();else library();}

    private static final class Hit{
        final VaultStore.Account a;final int index,rank;Hit(VaultStore.Account a,int i,int r){this.a=a;index=i;rank=r;}
    }
    private boolean editingFilters;
    private void history(){
        editingFilters=false;
        boolean scoped=!scope.isEmpty();
        screen(Page.HISTORY,scoped?"查找账号历史":"历史密码",this::backHistory);
        if(!scoped)vaultNav(1);
        VaultStore.Account owner=null;for(VaultStore.Account a:accounts)if(a.id.equals(scope))owner=a;
        if(owner!=null)add(content,VaultUi.identity(this,owner.service,owner.user,43),6);
        VaultUi.segments(content,new String[]{"按账号","按密码片段"},secretSearch?1:0,index->{
            boolean requested=index==1;if(requested!=secretSearch){secretSearch=requested;nearSearch=false;historyQuery="";visibleCount=60;historyOffset=0;history();}
        });
        EditText search=searchBox(secretSearch?"输入至少 3 个密码字符":"搜索服务名或账号",historyQuery,secretSearch);
        Switch approximate=new Switch(this);
        if(secretSearch){
            approximate.setText("允许近似片段");approximate.setContentDescription("允许近似密码片段，至少需要 5 个字符");
            approximate.setChecked(nearSearch);approximate.setMinHeight(Ui.dp(this,46));approximate.setTextColor(Ui.fg(this));add(content,approximate,4);
            note(content,"近似匹配从 5 个字符起生效。",1);
        }
        int active=(versionFilter>0?1:0)+(sourceFilter>0?1:0)+(timeFilter>0?1:0);
        LinearLayout heading=VaultUi.section(content,"版本记录","",12);
        heading.addView(VaultUi.textAction(this,active==0?"筛选版本":"筛选版本 · "+active,this::filters));
        LinearLayout list=Ui.column(this);add(content,list,0);
        Runnable render=()->{
            int request=++historyRevision;
            list.removeAllViews();
            String term=historyQuery,scopeId=scope;
            boolean secret=secretSearch,near=nearSearch;
            if(secret&&term.codePointCount(0,term.length())<3){note(list,"输入至少 3 个字符后显示匹配版本",12);return;}
            int kind=versionFilter,source=sourceFilter;
            long since=timeFilter==0?0:System.currentTimeMillis()-new int[]{0,7,30,90}[timeFilter]*86400000L;
            List<VaultStore.Account> library=accounts;
            main.postDelayed(()->{
                if(request!=historyRevision||isDestroyed())return;
                io.execute(()->{
                    List<Hit> matches=new ArrayList<>();
                    for(VaultStore.Account a:library){
                        if(request!=historyRevision)return;
                        if(!scopeId.isEmpty()&&!scopeId.equals(a.id))continue;
                        int identity=secret?0:VaultSearch.identity(term,a);
                        if(!secret&&identity==0)continue;
                        for(int i=0;i<a.versions.size();i++){
                            if(request!=historyRevision)return;
                            VaultStore.Version v=a.versions.get(i);
                            if(v.at<since||(kind==1&&i==0)||(kind==2&&i!=0))continue;
                            boolean image=v.source.equals("截图导入");
                            if(source==1&&!image||source==2&&image)continue;
                            int rank=secret?VaultSearch.fragment(term,v.password,near):identity;
                            if(rank>0)matches.add(new Hit(a,i,rank));
                        }
                    }
                    matches.sort(Comparator.<Hit>comparingInt(h->h.rank).reversed().thenComparing((x,y)->Long.compare(y.a.versions.get(y.index).at,x.a.versions.get(x.index).at)));
                    main.post(()->{if(request==historyRevision&&!isDestroyed())historyResults(list,matches,secret);});
                });
            },term.isEmpty()?0:90);
        };
        approximate.setOnCheckedChangeListener((b,on)->{nearSearch=on;historyOffset=0;render.run();});
        watch(search,()->{historyQuery=search.getText().toString();visibleCount=60;historyOffset=0;render.run();});render.run();
    }

    private void historyResults(LinearLayout list,List<Hit> matches,boolean secret){
        if(matches.isEmpty()){empty(list,"没有找到匹配的版本","试试其他关键词或调整筛选条件。");return;}
        int limit=Math.min(visibleCount,matches.size());
        for(int i=0;i<limit;i++){
            Hit h=matches.get(i);VaultStore.Version v=h.a.versions.get(h.index);VaultUi.line(list,0);
            LinearLayout row=Ui.row(this);Ui.interactive(row,0,10);Ui.pad(row,2,12,4,12);add(list,row,0);
            VaultUi.square(row,VaultUi.serviceIcon(this,h.a.service,35),35);VaultUi.space(row,10);
            LinearLayout copy=Ui.column(this);VaultUi.flex(row,copy);
            TextView service=Ui.label(this,h.a.service,16,true);VaultUi.limited(service,2);add(copy,service,0);
            if(!h.a.user.isEmpty()){TextView account=Ui.muted(this,h.a.user);VaultUi.limited(account,1);add(copy,account,3);}
            note(copy,stamp(v.at)+(secret&&h.rank<80?" · 近似片段":""),5);
            VaultUi.space(row,5);row.addView(VaultUi.chip(this,(h.index==0?"当前 · ":"")+"v"+(h.a.versions.size()-h.index)));VaultUi.space(row,5);
            VaultUi.chevron(row,false);
            clickable(row,()->{ScrollView sc=pageScroll();historyOffset=sc==null?0:sc.getScrollY();openVersion(h.a,h.index,Page.HISTORY,"details");});
        }
        if(matches.size()>limit)add(list,button("加载更多",false,()->{ScrollView sc=pageScroll();historyOffset=sc==null?0:sc.getScrollY();visibleCount+=60;history();}),10);
        restoreScroll(historyOffset);
    }
    private void filters(){
        editingFilters=true;screen(Page.HISTORY,"筛选历史版本",this::history);
        int[] draft={versionFilter,sourceFilter,timeFilter};
        filterSection("版本",new String[]{"全部版本","仅历史版本","仅当前版本"},draft,0);
        filterSection("来源",new String[]{"全部来源","截图导入","手动录入或更新"},draft,1);
        filterSection("保存时间",new String[]{"全部时间","最近 7 天","最近 30 天","最近 90 天"},draft,2);
        add(content,button("应用筛选",true,()->{versionFilter=draft[0];sourceFilter=draft[1];timeFilter=draft[2];visibleCount=60;historyOffset=0;history();}),16);
        add(content,VaultUi.textAction(this,"清除筛选",()->{versionFilter=sourceFilter=timeFilter=0;visibleCount=60;historyOffset=0;history();}),4);
    }
    private void filterSection(String heading,String[] labels,int[] draft,int group){
        VaultUi.section(content,heading,"",13);
        LinearLayout list=VaultUi.shell(this);add(content,list,8);
        for(int i=0;i<labels.length;i++){
            if(i>0)VaultUi.line(list,12);
            LinearLayout row=Ui.row(this);Ui.pad(row,14,2,12,2);Ui.interactive(row,0,10);row.setMinimumHeight(Ui.dp(this,48));
            VaultUi.flex(row,Ui.label(this,labels[i],15,false));View check=new ToolIcon(this,"check",Ui.accent(this),18);check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);VaultUi.square(row,check,22);
            int item=i;Runnable paint=()->{boolean selected=draft[group]==item;row.setSelected(selected);check.setVisibility(selected?View.VISIBLE:View.INVISIBLE);};paint.run();
            row.setTag(paint);row.setOnClickListener(v->{draft[group]=item;for(int n=0;n<list.getChildCount();n++)if(list.getChildAt(n).getTag() instanceof Runnable)((Runnable)list.getChildAt(n).getTag()).run();});
            add(list,row,0);
        }
    }
    private void backHistory(){
        if(editingFilters){history();return;}
        if(!scope.isEmpty()){scope="";historyQuery="";secretSearch=false;detail();}
        else {historyQuery="";secretSearch=false;library();}
    }

    private int timelineLimit=60;
    private void openVersion(VaultStore.Account a,int i,Page from,String tab){
        accountId=a.id;selected=i;against=selected==0?1:0;versionFrom=from;viewTab=tab;timelineLimit=60;versions();
    }
    private void versions(){
        VaultStore.Account a=account();if(a==null){library();return;}
        screen(Page.VERSIONS,"密码历史",this::backVersions);
        LinearLayout heading=Ui.row(this);add(content,heading,7);VaultUi.flex(heading,VaultUi.identity(this,a.service,a.user,47));
        if(versionFrom==Page.HISTORY)heading.addView(VaultUi.textAction(this,"账号详情",()->{accountFrom=Page.HISTORY;detail();}));
        LinearLayout tabs=Ui.row(this);add(content,tabs,14);
        String[] labels={"详情","时间线","对比"};String[] ids={"details","timeline","compare"};
        int count=a.versions.size()<2?2:3;
        for(int i=0;i<count;i++){
            String id=ids[i];boolean active=id.equals(viewTab);LinearLayout tab=Ui.column(this);Ui.interactive(tab,0,5);tab.setSelected(active);
            TextView label=Ui.label(this,labels[i],16,active);label.setTextColor(active?Ui.fg(this):Ui.mutedColor(this));label.setGravity(android.view.Gravity.CENTER);
            label.setMinHeight(Ui.dp(this,44));Ui.pad(label,12,3,12,3);tab.addView(label);
            View indicator=new View(this);indicator.setBackgroundColor(active?Ui.accent(this):0);tab.addView(indicator,new LinearLayout.LayoutParams(-1,Ui.dp(this,2)));
            tab.setOnClickListener(v->{if(!active){viewTab=id;versions();}});tabs.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
        }
        VaultUi.line(content,0);
        if("timeline".equals(viewTab)){
            LinearLayout timeline=VaultUi.shell(this);add(content,timeline,16);
            int total=Math.min(timelineLimit,a.versions.size());
            for(int i=0;i<total;i++){
                final int index=i;VaultStore.Version v=a.versions.get(i);
                if(i>0)VaultUi.line(timeline,40);
                LinearLayout row=Ui.row(this);Ui.pad(row,14,12,12,12);Ui.interactive(row,0,12);add(timeline,row,0);
                View dot=new View(this);dot.setBackground(Ui.outline(this,i==0?Ui.accent(this):Ui.surface(this),8,i==0?Ui.accent(this):Ui.mutedColor(this)));
                dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);VaultUi.square(row,dot,10);VaultUi.space(row,15);
                LinearLayout copy=Ui.column(this);VaultUi.flex(row,copy);head(copy,"版本 "+(a.versions.size()-i)+(i==0?" · 当前":""),16);note(copy,stamp(v.at),5);
                row.addView(VaultUi.chip(this,v.source));VaultUi.space(row,6);VaultUi.chevron(row,false);
                clickable(row,()->{selected=index;against=index==0?1:0;viewTab="details";versions();});
            }
            if(total<a.versions.size())add(content,button("加载更多版本",false,()->{ScrollView sc=pageScroll();int y=sc==null?0:sc.getScrollY();timelineLimit+=60;versions();restoreScroll(y);}),8);
        }else if("compare".equals(viewTab)){
            LinearLayout column=new LinearLayout(this);boolean wide=getResources().getConfiguration().screenWidthDp>=620;
            column.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);add(content,column,5);
            List<SecretLine> pair=new ArrayList<>(2);versionCard(column,a,selected,true,wide,true,pair);versionCard(column,a,against,true,wide,false,pair);
            note(content,"同时显示两个密码后，会标出变更范围。",8);
        }else versionCard(content,a,selected,false,false,true,null);
    }
    private void versionCard(LinearLayout parent,VaultStore.Account a,int i,boolean compare,boolean wide,boolean first,List<SecretLine> pair){
        if(i<0||i>=a.versions.size())return;
        VaultStore.Version v=a.versions.get(i);LinearLayout c=Ui.card(this);
        if(wide){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(!first)p.leftMargin=Ui.dp(this,10);p.topMargin=Ui.dp(this,12);parent.addView(c,p);}else add(parent,c,12);
        if(compare){
            note(c,first?"选中版本":"对照版本",0);
            LinearLayout pick=Ui.row(this);Ui.interactive(pick,Ui.raised(this),12);Ui.pad(pick,14,5,13,5);pick.setMinimumHeight(Ui.dp(this,47));
            VaultUi.flex(pick,Ui.label(this,"版本 "+(a.versions.size()-i)+(i==0?" · 当前":""),16,true));VaultUi.chevron(pick,true);pick.setContentDescription((first?"选择查看版本":"选择对照版本")+"，版本 "+(a.versions.size()-i));
            clickable(pick,()->choose(a,first));add(c,pick,8);
        }else head(c,"版本 "+(a.versions.size()-i),19);
        LinearLayout meta=Ui.row(this);VaultUi.flex(meta,Ui.label(this,i==0?"当前密码":"历史密码",14,true));meta.addView(VaultUi.chip(this,v.source));add(c,meta,15);
        secret(c,v,pair);note(c,stamp(v.at),8);
    }
    private void choose(VaultStore.Account a,boolean first){
        String[] labels=new String[a.versions.size()];
        for(int n=0;n<labels.length;n++)labels[n]="版本 "+(labels.length-n)+(n==0?" · 当前":"")+"    "+stamp(a.versions.get(n).at);
        dialog=VaultUi.show(VaultUi.dialog(this).setTitle(first?"选择查看版本":"选择对照版本").setSingleChoiceItems(labels,first?selected:against,(d,which)->{
            if(first){if(which==against)against=selected;selected=which;}else{if(which==selected)selected=against;against=which;}
            d.dismiss();versions();
        }).setNegativeButton("取消",null));
    }
    private static final class SecretLine{
        final TextView value;final String password;boolean visible;
        SecretLine(TextView value,String password){this.value=value;this.password=password;}
    }
    private void secret(LinearLayout card,VaultStore.Version version,List<SecretLine> pair){
        LinearLayout row=Ui.row(this);add(card,row,3);
        TextView value=Ui.label(this,"••••••••••",20,true);value.setTypeface(Typeface.MONOSPACE);
        value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);value.setSaveEnabled(false);VaultUi.flex(row,value);
        SecretLine item=new SecretLine(value,version.password);if(pair!=null)pair.add(item);
        View eye=VaultUi.actionIcon(this,"eye","显示密码",()->{});VaultUi.square(row,eye,45);
        eye.setOnClickListener(v->{
            item.visible=!item.visible;eye.setSelected(item.visible);eye.setContentDescription(item.visible?"隐藏密码":"显示密码");
            boolean highlight=pair!=null&&pair.size()==2&&pair.get(0).visible&&pair.get(1).visible;
            if(pair==null)item.value.setText(item.visible?item.password:"••••••••••");
            else for(SecretLine entry:pair){
                SecretLine other=pair.get(0)==entry?pair.get(1):pair.get(0);
                entry.value.setText(!entry.visible?"••••••••••":highlight?diff(entry.password,other.password):entry.password);
            }
        });
    }
    private CharSequence diff(String s,String other){
        int first=0,last=s.length(),lastOther=other.length();
        while(first<last&&first<lastOther){
            int cp=s.codePointAt(first);if(cp!=other.codePointAt(first))break;first+=Character.charCount(cp);
        }
        while(first<last&&first<lastOther){
            int cp=s.codePointBefore(last);if(cp!=other.codePointBefore(lastOther))break;last-=Character.charCount(cp);lastOther-=Character.charCount(cp);
        }
        android.text.SpannableString str=new android.text.SpannableString(s);
        if(first<last){str.setSpan(new android.text.style.ForegroundColorSpan(Ui.accent(this)),first,last,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            str.setSpan(new android.text.style.UnderlineSpan(),first,last,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
        return str;
    }
    private void backVersions(){if(versionFrom==Page.HISTORY)history();else detail();}

    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this)||working)return;
        switch(page){case ACCOUNT:backAccount();break;case EDIT:backEdit();break;case HISTORY:backHistory();break;case VERSIONS:backVersions();break;default:super.onBackPressed();}
    }
}
