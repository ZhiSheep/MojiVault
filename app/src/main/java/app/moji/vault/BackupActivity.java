package app.moji.vault;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewParent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;

public final class BackupActivity extends MojiActivity {
    private static final int EXPORT = 71, IMPORT = 72;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private DavConnection connection;
    private WebDavClient client;
    private List<String> versions = Collections.emptyList();
    private boolean haveListing, busy, ready, choosingExport;
    private int workId, deferredCode, deferredResult;
    private Uri deferredUri;
    private String stageId;
    private boolean cloudExport;
    private String savedPage = "home";
    private int listLimit = 30, listScroll;
    private static final class Remote {
        final DavConnection settings;
        final WebDavClient webdav;
        final List<String> names;
        Remote(DavConnection settings, WebDavClient webdav, List<String> names) {
            this.settings = settings; this.webdav = webdav; this.names = names;
        }
    }
    private String viewName = "home", notice = "";
    private final BackupUiState uiState=new BackupUiState();
    private String restoreFile;
    private Uri restoreUri;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        SecurityWindow.apply(this,getWindow());
        if (saved != null) {
            savedPage = saved.getString("backup.page", "home");
            restoreFile = saved.getString("restore.file");
            restoreUri = saved.getParcelable("restore.uri");
            cloudExport = saved.getBoolean("upload");
            choosingExport = saved.getBoolean("export.picker");
            stageId = saved.getString("export.stage");
            listLimit = saved.getInt("list.limit",30);
            listScroll = saved.getInt("list.scroll");
        }
        home();
        work("正在读取连接设置…", () -> {
            removeOldStages();
            DavConnection settings = DavConnection.read(this);
            return settings == null ? null : new Remote(settings, settings.connect(), Collections.emptyList());
        }, remote -> {
            if (remote != null) { connection = remote.settings; client = remote.webdav; }
            notice = "";
            startReady();
        }, error -> {
            notice = explain(error);
            startReady();
        });
    }

    @Override protected void onStart(){SecurityWindow.apply(this,getWindow());super.onStart();}

    private void startReady() {
        ready = true;
        if (deferredCode != 0) {
            int code = deferredCode; deferredCode = 0;
            handleFileResult(code, deferredResult, deferredUri);
        } else if ("restore".equals(savedPage) && (restoreUri != null || client != null && restoreFile != null)) {
            restorePage();
        } else if ("list".equals(savedPage) && client != null) {
            refresh();
        } else if ("setup".equals(savedPage)) {
            setup();
        } else if ("export".equals(savedPage) && !choosingExport && VaultStore.exists(this) && VaultStore.isAuto(this)) {
            beginBackup(cloudExport);
        } else home();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("backup.page", viewName);
        out.putBoolean("upload", cloudExport);
        out.putBoolean("export.picker", choosingExport);
        out.putString("export.stage", choosingExport ? stageId : null);
        out.putInt("list.limit",listLimit);
        if ("list".equals(viewName)) rememberListPosition();
        out.putInt("list.scroll",listScroll);
        if ("restore".equals(viewName)) {
            out.putString("restore.file", restoreFile);
            out.putParcelable("restore.uri", restoreUri);
        }
    }

    private void show(String view,android.view.View content) {
        viewName=view;uiState.updateNotice(notice);uiState.updateBusy(busy);
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);
        root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);root.setSaveFromParentEnabled(false);
        root.addView(content,new android.widget.FrameLayout.LayoutParams(-1,-1));Ui.window(this,root);
    }
    private void rememberListPosition() {if("list".equals(viewName))listScroll=uiState.listPosition();}
    private void say(String text) {notice=text==null?"":text;uiState.updateNotice(notice);}

    private void home() {
        boolean hasVault=VaultStore.exists(this),connected=client!=null,auto=hasVault&&VaultStore.isAuto(this);
        Runnable primary=!connected?this::setup:hasVault?()->beginBackup(true):this::refresh;
        show("home",BackupCompose.home(this,uiState,connected,hasVault,auto,connected?client.location():"",primary,
                this::refresh,this::setup,()->beginBackup(false),()->filePicker(false)));
    }

    private void listPage() {
        java.util.List<BackupItem> items=new java.util.ArrayList<>();
        for(String name:versions.subList(0,Math.min(listLimit,versions.size()))) {
            items.add(new BackupItem(WebDavClient.displayTime(name),"恢复此版本",()->{
                rememberListPosition();restoreFile=name;restoreUri=null;notice="";restorePage();
            }));
        }
        Runnable more=()->{rememberListPosition();listLimit+=30;listPage();};
        show("list",BackupCompose.list(this,uiState,items,haveListing&&versions.isEmpty(),listLimit<versions.size(),listScroll,more,this::refresh));
    }

    private void setup() {
        notice="";
        boolean connected=connection!=null;
        String endpoint=connected?connection.url:"",user=connected?connection.user:"",secret=connected?connection.secret:"";
        java.util.function.Consumer<DavInput> save=input->{
            DavConnection candidate=new DavConnection(input.getEndpoint(),input.getUser(),input.getSecret());
            work("正在验证目录访问权限…",()->{
                WebDavClient candidateClient=candidate.connect();List<String> names=candidateClient.list();candidate.persist(this);
                return new Remote(candidate,candidateClient,names);
            },remote->{client=remote.webdav;connection=remote.settings;versions=remote.names;haveListing=true;
                listLimit=30;listScroll=0;notice="连接已保存";home();});
        };
        Runnable disconnect=()->GlassDialogs.show(GlassDialogs.builder(this).setTitle("断开 WebDAV 连接？")
                .setMessage("清除本机保存的网盘凭据。远端备份将保留。")
                .setNegativeButton("取消",null).setPositiveButton("断开",(dialog,which)->{
                    work("正在清除连接…",()->{DavConnection.clear(this);return true;},done->{client=null;connection=null;
                        versions=Collections.emptyList();haveListing=false;notice="已断开网盘连接";home();});
                }));
        show("setup",BackupCompose.setup(this,uiState,endpoint,user,secret,connected,save,disconnect));
    }

    private void refresh() {
        if (client == null) { home(); return; }
        if ("list".equals(viewName)) rememberListPosition();
        notice = ""; listPage();
        WebDavClient current = client;
        work("正在读取网盘备份…", current::list, list -> {
            versions = list; haveListing = true; notice = ""; listPage();
        });
    }

    private void beginBackup(boolean cloud) {
        if(cloud&&client==null){setup();return;}
        cloudExport=cloud;notice="";
        if(!VaultStore.isAuto(this)){prepareBackup(cloud,new char[0]);return;}
        show("export",BackupCompose.export(this,uiState,cloud,pass->{if(busy){Arrays.fill(pass,'\0');return;}prepareBackup(cloud,pass);}));
    }

    private void prepareBackup(boolean cloud, char[] pass) {
        WebDavClient current=client;
        String id=UUID.randomUUID().toString();
        if(!cloud)stageId=id;
        work(cloud?"正在加密并上传…":"正在生成加密文件…",()->{
            byte[] data;
            try { data=VaultStore.portableSnapshot(this,pass); }
            finally { Arrays.fill(pass,'\0'); }
            if(cloud) return current.upload(data);
            File stage=stageFile(id);
            boolean complete=false;
            try(FileOutputStream out=new FileOutputStream(stage)){
                out.write(data);out.getFD().sync();complete=true;
            } finally { if(!complete)stage.delete(); }
            return id;
        },result->{
            if(cloud){
                java.util.ArrayList<String> updated = new java.util.ArrayList<>(versions);
                updated.add(0,result);versions=updated;
                notice="已备份至网盘";home();
            } else {
                stageId=result;choosingExport=true;filePicker(true);
            }
        });
    }

    private File stageFile(String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f-]{36}")) throw new IOException("请重新生成备份后导出。");
        return new File(getCacheDir(),"export-"+id+".mvault");
    }

    private void discard(String id) {
        if(id!=null)try { stageFile(id).delete(); } catch(IOException ignored) {}
    }

    private void removeOldStages() {
        File[] files=getCacheDir().listFiles((dir,name)->name.matches("export-[0-9a-f-]{36}\\.mvault"));
        if(files==null)return;
        long cutoff=System.currentTimeMillis()-24*60*60*1000L;
        for(File file:files)if(file.lastModified()<cutoff&&!file.getName().equals("export-"+stageId+".mvault"))file.delete();
    }

    private void filePicker(boolean export) {
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(export ? "application/octet-stream" : "*/*");
        if (export) intent.putExtra(Intent.EXTRA_TITLE, "墨记密码库-" + LocalDate.now() + ".mvault");
        try { startActivityForResult(intent, export ? EXPORT : IMPORT); }
        catch (android.content.ActivityNotFoundException unavailable) {
            if(export){discard(stageId);stageId=null;choosingExport=false;}
            say("本机没有可用的文件选择器。");
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent intent) {
        super.onActivityResult(code,result,intent);
        if(code!=IMPORT&&code!=EXPORT)return;
        Uri uri=intent==null?null:intent.getData();
        if(!ready){deferredCode=code;deferredResult=result;deferredUri=uri;return;}
        handleFileResult(code,result,uri);
    }

    private void handleFileResult(int code,int result,Uri uri) {
        String selectedStage=stageId;
        if(code==EXPORT){stageId=null;choosingExport=false;}
        if(result!=RESULT_OK||uri==null||!"content".equals(uri.getScheme())){
            if(code==EXPORT)discard(selectedStage);
            notice=result==RESULT_OK?"所选文件位置不可用。":"";
            home();return;
        }
        if(code==IMPORT){restoreFile=null;restoreUri=uri;notice="";restorePage();return;}
        home();
        work("正在导出加密文件…",()->{
            File source=stageFile(selectedStage);
            try {
                if(!source.isFile())throw new IOException("临时备份已过期，请重新导出。");
                try(InputStream data=new FileInputStream(source);
                    OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("文件无法写入。");
                    byte[] chunk=new byte[16384];int n;
                    while((n=data.read(chunk))!=-1)out.write(chunk,0,n);
                }
            } finally { source.delete(); }
            return true;
        },done->{notice="加密文件已导出";home();});
    }

    private void restorePage() {
        boolean existing=VaultStore.exists(this),localPassword=existing&&!VaultStore.isAuto(this);
        String title=restoreFile==null?"从文件恢复":WebDavClient.displayTime(restoreFile);
        show("restore",BackupCompose.restore(this,uiState,title,existing,localPassword,(sourcePass,localPass)->{
            if(busy){Arrays.fill(sourcePass,'\0');Arrays.fill(localPass,'\0');return;}
            final String file=restoreFile;final Uri uri=restoreUri;final WebDavClient current=client;
            work("正在读取并验证备份…",()->{
                try {
                    byte[] encrypted;
                    if(uri!=null){try(InputStream stream=getContentResolver().openInputStream(uri)){encrypted=WebDavClient.readLimited(stream,VaultStore.MAX_BYTES);}}
                    else {if(current==null||file==null)throw new IOException("请重新选择备份。");encrypted=current.download(file);}
                    return VaultStore.restore(this,encrypted,sourcePass,localPass);
                } finally {Arrays.fill(sourcePass,'\0');Arrays.fill(localPass,'\0');}
            },count->{restoreFile=null;restoreUri=null;notice=count==0?"恢复完成，密码库已是最新":"恢复完成，已加入 "+count+" 个版本";home();});
        }));
    }

    private void returnHome() { restoreFile = null; restoreUri = null; notice = ""; home(); }

    private interface Job<T> { T run() throws Exception; }
    private interface Done<T> { void accept(T result) throws Exception; }

    private <T> void work(String caption, Job<T> job, Done<T> done) {
        work(caption,job,done,e -> say(explain(e)));
    }

    private <T> void work(String caption, Job<T> job, Done<T> done, Done<Exception> failure) {
        if (busy) return;
        int id=++workId;
        busy = true;
        say(caption);
        uiState.updateBusy(true);
        worker.execute(() -> {
            try {
                T result = job.run();
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing() || id!=workId) return;
                    idle();
                    try { done.accept(result); } catch (Exception invalid) { say(explain(invalid)); }
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing() || id!=workId) return;
                    idle(); try { failure.accept(error); } catch(Exception invalid) { say(explain(invalid)); }
                });
            }
        });
    }

    private void idle() { busy = false; uiState.updateBusy(false); }
    private static String explain(Exception e) {
        if (e instanceof SSLException) return "HTTPS 证书或安全连接验证失败，请检查网盘地址。";
        if (e instanceof UnknownHostException) return "无法找到网盘服务器，请检查地址或网络。";
        if (e instanceof SocketTimeoutException) return "连接网盘超时，请稍后重试。";
        String text = e.getMessage();
        if (text != null && text.matches("(?s).*[\\u3400-\\u9fff].*")) return text;
        return "操作未能完成，请检查密码、文件或网盘连接。";
    }

    @Override public void onBackPressed() {
        if (busy) {
            if ("list".equals(viewName) && client!=null) {
                ++workId;client.cancel();idle();returnHome();return;
            }
            finish();return;
        }
        if ("home".equals(viewName)) super.onBackPressed();
        else if ("restore".equals(viewName) && restoreFile!=null) {
            restoreFile=null;restoreUri=null;notice="";
            if(haveListing)listPage();else refresh();
        } else returnHome();
    }

    @Override protected void onDestroy() {
        if (client != null && "list".equals(viewName)) client.cancel();
        if (stageId!=null && (!choosingExport || isFinishing())) {
            String unused=stageId;
            worker.execute(()->discard(unused));
        }
        worker.shutdown();
        super.onDestroy();
    }
}
