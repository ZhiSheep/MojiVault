package app.moji.vault;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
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
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private VaultStore.Session session;
    private List<VaultStore.Account> accounts=new ArrayList<>();
    private Page page=Page.GATE,accountFrom=Page.LIBRARY,versionFrom=Page.ACCOUNT,editFrom=Page.LIBRARY;
    private LinearLayout content;
    private String startAction="",query="",historyQuery="",scope="",accountId="";
    private boolean started,topLevelTab;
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
        topLevelTab=state!=null?state.getBoolean("topLevelTab",false):getIntent().getBooleanExtra("topLevelTab",false);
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
        state.putBoolean("topLevelTab",topLevelTab);
    }

    @Override protected void onStop() {
        super.onStop();started=false;forget();
        if(dialog!=null){dialog.dismiss();dialog=null;}
        // Remove text and editable fields before allowing an activity to remain stopped.
        disposeSensitiveCompositions(content);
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

    private static void disposeSensitiveCompositions(View root){
        if(root==null)return;
        if(root instanceof androidx.compose.ui.platform.ComposeView)
            ((androidx.compose.ui.platform.ComposeView)root).disposeComposition();
        if(root instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++)disposeSensitiveCompositions(group.getChildAt(i));
        }
    }
    private void screen(Page next,String title,Runnable back){
        disposeSensitiveCompositions(content);
        historyRevision++;page=next;
        boolean overview=next==Page.LIBRARY||(next==Page.HISTORY&&scope.isEmpty());
        FrameLayout root=new FrameLayout(this);LinearLayout frame=Ui.column(this);
        root.addView(frame,new FrameLayout.LayoutParams(-1,-1));
        frame.addView(VaultHeaderCompose.create(this,title,overview,next==Page.GATE&&topLevelTab,session!=null&&!session.auto,session!=null,
            ()->{forget();gate(null);},anchor->{
                GlassMenu menu=new GlassMenu(this,anchor,Ui.scrollLayer(content));
                menu.item("backup","备份与恢复",()->startActivity(new Intent(this,BackupActivity.class)))
                    .item("settings","密码库设置",()->startActivity(new Intent(this,VaultAccessSettingsActivity.class)));
                menu.show();
            },this::showAddMenu),new LinearLayout.LayoutParams(-1,-2));
        content=Ui.contentScroll(this,frame);Ui.window(this,root);
        content.setSaveFromParentEnabled(false);
        content.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if(Ui.apple(this)&&topLevelTab&&(next==Page.GATE||next==Page.LIBRARY||(next==Page.HISTORY&&scope.isEmpty()&&!editingFilters))){
            Ui.pad(content,18,14,18,104);
            View tabs=AppleNavigation.create(this,"vault",this::navigateTab);
            root.addView(tabs,new FrameLayout.LayoutParams(-1,Ui.dp(this,64),android.view.Gravity.BOTTOM));
            root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                android.view.WindowInsets in=root.getRootWindowInsets();boolean keyboard=in!=null&&in.isVisible(android.view.WindowInsets.Type.ime());
                tabs.setVisibility(keyboard?View.GONE:View.VISIBLE);
            });
            getWindow().setNavigationBarColor(Ui.surface(this));
        }
    }
    private void navigateTab(String tab){
        if(working||!("home".equals(tab)||"settings".equals(tab)))return;
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("mainTab",tab));
        finish();
    }
    private void showAddMenu(View anchor){
        if(session==null||working)return;
        new GlassMenu(this,anchor,Ui.scrollLayer(content)).title("添加账号")
            .item("key-round","手动添加",()->editor(null,false)).item("scan","截图导入",this::openOcr).show();
    }
    private void add(LinearLayout parent,View v,int top){Ui.add(parent,v,top);}
    private void say(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private String failure(Exception e){
        if(e instanceof java.io.IOException||e instanceof GeneralSecurityException) {
            String m=e.getMessage();
            if(m!=null&&m.matches(".*[\\p{IsHan}].*"))return m;
        }
        return "操作未完成，请检查设备存储后重试";
    }
    private String stamp(long at){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(at));}
    private VaultStore.Account account(){for(VaultStore.Account a:accounts)if(a.id.equals(accountId))return a;return null;}

    private void gate(String error) {
        screen(Page.GATE,"密码库",this::finish);
        VaultGateCompose.attach(this,content,VaultStore.isAuto(this),error,capture!=null,password->{
            if(working){Arrays.fill(password,'\0');return;}openSession(password);
        },this::enterVault,()->startActivity(new Intent(this,BackupActivity.class)));
    }

    private void openSession(char[] password) {
        int epoch=generation;working=true;
        screen(Page.GATE,"密码库",this::finish);
        VaultStatusCompose.loading(this,content,password==null?"正在打开…":"正在解锁…");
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
        add(content,NotificationSegments.create(this,new String[]{"账号","历史密码"},selected,index->{
            if(index==0&&page!=Page.LIBRARY)library();
            else if(index==1&&page!=Page.HISTORY){scope="";visibleCount=60;historyOffset=0;history();}
        }),0);
    }
    private void library(){
        screen(Page.LIBRARY,"密码库",this::finish);Ui.pad(content,18,14,18,104);
        VaultLibraryCompose.attach(this,content,accounts,query,favorites,visibleCount,new VaultLibraryActions(){
            @Override public void queryChanged(String value){query=value;visibleCount=60;libraryOffset=0;}
            @Override public void history(){scope="";visibleCount=60;historyOffset=0;VaultActivity.this.history();}
            @Override public void favoriteFilter(){favorites=!favorites;visibleCount=60;libraryOffset=0;library();}
            @Override public void open(String id){ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();accountId=id;accountFrom=Page.LIBRARY;detail();}
            @Override public void toggleFavorite(String id){
                VaultStore.Account found=null;for(VaultStore.Account a:accounts)if(a.id.equals(id)){found=a;break;}
                if(found==null)return;boolean current=found.favorite;ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();
                change(open->{VaultStore.favorite(VaultActivity.this,open,id,!current);return id;},ignored->library());
            }
            @Override public void more(){ScrollView sc=pageScroll();libraryOffset=sc==null?0:sc.getScrollY();visibleCount+=60;library();}
        });
        FrameLayout root=Ui.screenRoot(this);View source=Ui.scrollLayer(content);
        if(root!=null&&!Ui.apple(this))FloatingAdd.attach(this,root,source,"添加账号",this::showAddMenu);
        restoreScroll(libraryOffset);
    }
    private void editor(VaultStore.Account existing,boolean screenshot) {
        screen(Page.EDIT,screenshot?"核对截图":existing==null?"添加账号":"更新密码",this::backEdit);
        editFrom=existing==null?Page.LIBRARY:Page.ACCOUNT;
        OcrActivity.Result sample=screenshot?capture:null;editDirty=sample!=null;
        java.util.HashSet<String> known=new java.util.HashSet<>();
        for(VaultStore.Account a:accounts)known.add(VaultStore.identity(a.service,a.user));
        VaultEditorCompose.attach(this,content,existing,sample,known,new VaultEditorActions(){
            @Override public void dirty(){editDirty=true;}
            @Override public void save(String service,String user,String password,boolean remove){
                Uri cleanup=sample!=null&&remove?sample.source:null;
                change(open->VaultStore.save(VaultActivity.this,open,existing==null?null:existing.id,service,user,password,sample!=null?"截图导入":existing!=null?"手动更新":"手动录入"),id->{
                    capture=null;editDirty=false;accountId=id;accountFrom=Page.LIBRARY;detail();say("已保存");
                    if(cleanup!=null)ScreenshotCleanup.offer(VaultActivity.this,cleanup);
                });
            }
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
        VaultAccountCompose.attach(this,content,a,new VaultAccountActions(){
            @Override public void toggleFavorite(){change(s->{VaultStore.favorite(VaultActivity.this,s,a.id,!a.favorite);return a.id;},id->detail());}
            @Override public void updatePassword(){editor(a,false);}
            @Override public void timeline(){openVersion(a,0,Page.ACCOUNT,"timeline");}
            @Override public void searchHistory(){scope=a.id;historyQuery="";secretSearch=false;visibleCount=60;historyOffset=0;history();}
            @Override public void remove(){
                dialog=VaultUi.show(VaultUi.dialog(VaultActivity.this).setTitle("移除这个账号？").setMessage(a.service+" 的本机记录和全部历史版本都会移除。")
                    .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->change(s->{VaultStore.remove(VaultActivity.this,s,a.id);return "";},id->{accountId="";library();})));
            }
        });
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
        int active=(versionFilter>0?1:0)+(sourceFilter>0?1:0)+(timeFilter>0?1:0);
        LinearLayout list=Ui.column(this);Runnable[] render={null};
        VaultHistoryControls.attach(this,content,owner,secretSearch,historyQuery,nearSearch,active,new VaultHistoryControlsActions(){
            @Override public void mode(boolean requested){if(requested!=secretSearch){secretSearch=requested;nearSearch=false;historyQuery="";visibleCount=60;historyOffset=0;history();}}
            @Override public void query(String value){historyQuery=value;visibleCount=60;historyOffset=0;if(render[0]!=null)render[0].run();}
            @Override public void approximate(boolean value){nearSearch=value;historyOffset=0;if(render[0]!=null)render[0].run();}
            @Override public void filters(){VaultActivity.this.filters();}
        });
        add(content,list,0);
        render[0]=()->{
            int request=++historyRevision;
            list.removeAllViews();
            String term=historyQuery,scopeId=scope;
            boolean secret=secretSearch,near=nearSearch;
            if(secret&&term.codePointCount(0,term.length())<3){VaultStatusCompose.note(this,list,"输入至少 3 个字符后显示匹配版本",12);return;}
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
        render[0].run();
    }

    private void historyResults(LinearLayout list,List<Hit> matches,boolean secret){
        int limit=Math.min(visibleCount,matches.size());
        List<VaultHistoryRow> rows=new ArrayList<>(limit);
        for(int i=0;i<limit;i++){
            Hit h=matches.get(i);VaultStore.Version v=h.a.versions.get(h.index);
            rows.add(new VaultHistoryRow(h.a.service,h.a.user,stamp(v.at)+(secret&&h.rank<80?" · 近似片段":""),
                    (h.index==0?"当前 · ":"")+"v"+(h.a.versions.size()-h.index)));
        }
        VaultHistoryCompose.attach(this,list,rows,matches.size()>limit,index->{
            if(index<0||index>=limit)return;Hit h=matches.get(index);
            ScrollView sc=pageScroll();historyOffset=sc==null?0:sc.getScrollY();openVersion(h.a,h.index,Page.HISTORY,"details");
        },()->{ScrollView sc=pageScroll();historyOffset=sc==null?0:sc.getScrollY();visibleCount+=60;history();});
        restoreScroll(historyOffset);
    }
    private void filters(){
        editingFilters=true;screen(Page.HISTORY,"筛选历史版本",this::history);
        VaultFiltersCompose.attach(this,content,versionFilter,sourceFilter,timeFilter,new VaultFiltersActions(){
            @Override public void apply(int version,int source,int time){versionFilter=version;sourceFilter=source;timeFilter=time;visibleCount=60;historyOffset=0;history();}
            @Override public void clear(){versionFilter=sourceFilter=timeFilter=0;visibleCount=60;historyOffset=0;history();}
        });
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
        VaultVersionsCompose.attach(this,content,a,selected,against,versionFrom==Page.HISTORY,viewTab,timelineLimit,new VaultVersionActions(){
            @Override public void showAccount(){accountFrom=Page.HISTORY;detail();}
            @Override public void tab(String tab){if(!tab.equals(viewTab)){viewTab=tab;versions();}}
            @Override public void openVersion(int index){selected=index;against=index==0?1:0;viewTab="details";versions();}
            @Override public void choose(boolean first){VaultActivity.this.choose(a,first);}
            @Override public void more(){ScrollView sc=pageScroll();int y=sc==null?0:sc.getScrollY();timelineLimit+=60;versions();restoreScroll(y);}
        });
    }
    private void choose(VaultStore.Account a,boolean first){
        String[] labels=new String[a.versions.size()];
        for(int n=0;n<labels.length;n++)labels[n]="版本 "+(labels.length-n)+(n==0?" · 当前":"")+"    "+stamp(a.versions.get(n).at);
        dialog=VaultUi.show(VaultUi.dialog(this).setTitle(first?"选择查看版本":"选择对照版本").setSingleChoiceItems(labels,first?selected:against,(d,which)->{
            if(first){if(which==against)against=selected;selected=which;}else{if(which==selected)selected=against;against=which;}
            d.dismiss();versions();
        }).setNegativeButton("取消",null));
    }
    private void backVersions(){if(versionFrom==Page.HISTORY)history();else detail();}

    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this)||working)return;
        switch(page){case ACCOUNT:backAccount();break;case EDIT:backEdit();break;case HISTORY:backHistory();break;case VERSIONS:backVersions();break;default:super.onBackPressed();}
    }
}
