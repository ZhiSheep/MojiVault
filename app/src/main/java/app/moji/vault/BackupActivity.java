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
    private LinearLayout body;
    private ProgressBar progress;
    private TextView message;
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

    private void screen(String view, String title) {
        viewName = view;
        body = Ui.screen(this, title, this::onBackPressed);
        progress = null;
        message = null;
    }

    private ScrollView scroll() {
        ViewParent parent=body.getParent();
        while (parent!=null && !(parent instanceof ScrollView)) parent=parent.getParent();
        return (ScrollView)parent;
    }

    private void rememberListPosition() {
        ScrollView scrolling=scroll();
        if(scrolling!=null)listScroll=scrolling.getScrollY();
    }

    private LinearLayout group(String title) {
        LinearLayout box = Ui.card(this);
        Ui.add(body, box, 14);
        Ui.add(box, Ui.label(this, title, 18, true), 0);
        return box;
    }

    private Button action(LinearLayout container, String text, boolean primary, Runnable callback) {
        Button button = Ui.button(this, text, primary, () -> { if (!busy) callback.run(); });
        Ui.add(container, button, 8);
        return button;
    }

    private void status(LinearLayout parent) {
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        Ui.add(parent, progress, 8);
        message = Ui.muted(this, notice);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);
        Ui.add(parent, message, 8);
    }

    private void say(String text) {
        notice = text == null ? "" : text;
        if (message != null) {
            message.setText(notice);
            message.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private void home() {
        screen("home", "备份与恢复");
        boolean hasVault = VaultStore.exists(this);
        LinearLayout cloud = Ui.card(this);
        int tint = Ui.accent(this), card = Ui.surface(this);
        int blend = Color.rgb((Color.red(card)*8+Color.red(tint)*2)/10,
                (Color.green(card)*8+Color.green(tint)*2)/10, (Color.blue(card)*8+Color.blue(tint)*2)/10);
        GradientDrawable hero = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{blend, card});
        hero.setCornerRadius(Ui.dp(this,24));
        cloud.setBackground(hero);
        Ui.pad(cloud,20,19,20,20);
        Ui.add(body,cloud,2);
        TextView connectionState = Ui.muted(this, client == null ? "WebDAV · 未连接" : "WebDAV · 已配置");
        Ui.add(cloud,connectionState,0);
        Ui.add(cloud,Ui.label(this,client == null ? "连接你的网盘" : "个人备份空间",24,true),6);
        Ui.add(cloud,Ui.muted(this,client == null ? "把账号和历史密码加密后保存到自己的网盘。" : client.location()),6);
        if (client == null) action(cloud, "连接 WebDAV", true, this::setup);
        else if (hasVault) action(cloud, "备份到网盘", true, () -> beginBackup(true));
        else action(cloud, "查看网盘备份", true, this::refresh);
        status(cloud);

        if (client != null) {
            LinearLayout remote = group("网盘");
            if (hasVault) row(remote,"history","查看网盘备份","按时间选择要恢复的版本",this::refresh);
            row(remote,"settings","连接设置","更换目录或网盘凭据",this::setup);
        }
        LinearLayout files = group("加密文件");
        if (hasVault) row(files,"vault","导出加密文件",VaultStore.isAuto(this) ? "自设备份口令，可在其他设备恢复" : "使用当前主密码保护备份",() -> beginBackup(false));
        row(files,"history","从文件恢复","导入备份，并保留本机已有的密码",() -> filePicker(false));
    }

    private void row(LinearLayout parent, String icon, String title, String detail, Runnable click) {
        LinearLayout row = Ui.row(this);
        Ui.interactive(row, Ui.surface(this), 14);
        Ui.pad(row,0,7,0,7);
        row.setMinimumHeight(Ui.dp(this,64));
        ToolIcon leading = new ToolIcon(this,icon,Ui.accent(this),21);
        leading.setBackground(Ui.shape(this,Ui.raised(this),12));
        row.addView(leading,new LinearLayout.LayoutParams(Ui.dp(this,38),Ui.dp(this,38)));
        LinearLayout text = Ui.column(this);
        Ui.pad(text,12,0,8,0);
        text.addView(Ui.label(this,title,16,true));
        if (detail!=null && !detail.isEmpty()) text.addView(Ui.muted(this,detail));
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(new ToolIcon(this,"forward",Ui.mutedColor(this),16),new LinearLayout.LayoutParams(Ui.dp(this,24),Ui.dp(this,32)));
        row.setOnClickListener(v->{if(!busy)click.run();});
        Ui.add(parent,row,4);
    }

    private void listPage() {
        screen("list","网盘备份");
        LinearLayout list=group("已保存的版本");
        status(list);
        if (haveListing && versions.isEmpty()) Ui.add(list,Ui.muted(this,"这个目录还没有墨记备份。"),8);
        for(String name:versions.subList(0,Math.min(listLimit,versions.size()))) {
            row(list,"history",WebDavClient.displayTime(name),"恢复此版本",()->{
                rememberListPosition();restoreFile=name; restoreUri=null; notice=""; restorePage();
            });
        }
        if(listLimit<versions.size()) action(list,"显示更多备份",false,()->{rememberListPosition();listLimit+=30;listPage();});
        action(list,"刷新备份列表",false,this::refresh);
        ScrollView scrolling=scroll();
        if(scrolling!=null)scrolling.post(()->scrolling.scrollTo(0,listScroll));
    }

    private EditText field(LinearLayout parent, String title, String hint, String value, boolean secret) {
        Ui.add(parent, Ui.label(this, title, 14, true), 12);
        EditText edit = Ui.field(this, hint);
        edit.setSingleLine(true);
        edit.setSaveEnabled(false);
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD :
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        edit.setText(value);
        Ui.add(parent, edit, 4);
        return edit;
    }

    private void setup() {
        notice = "";
        screen("setup", "WebDAV 连接");
        LinearLayout config = group("网盘目录");
        Ui.add(config, Ui.muted(this, "使用网盘已创建的 HTTPS 目录和 WebDAV 应用密码。"), 6);
        EditText endpoint = field(config, "目录地址", "https://…/dav/", connection == null ? "" : connection.url, false);
        endpoint.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = field(config, "用户名", "匿名目录可留空", connection == null ? "" : connection.user, false);
        EditText secret = field(config, "网盘密码", "WebDAV 应用密码", connection == null ? "" : connection.secret, true);
        if(connection!=null && !connection.secret.isEmpty()) {
            TextWatcher forgetSavedSecret = new TextWatcher() {
                private boolean stillPrefilled=true;
                @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                    if(stillPrefilled) { stillPrefilled=false;secret.setText(""); }
                }
                @Override public void afterTextChanged(Editable s) {}
            };
            endpoint.addTextChangedListener(forgetSavedSecret);
            user.addTextChangedListener(forgetSavedSecret);
        }
        action(config, "测试并保存", true, () -> {
            DavConnection candidate = new DavConnection(endpoint.getText().toString().trim(), user.getText().toString().trim(), secret.getText().toString());
            work("正在验证目录访问权限…", () -> {
                WebDavClient candidateClient = candidate.connect();
                List<String> names = candidateClient.list();
                candidate.persist(this);
                return new Remote(candidate, candidateClient, names);
            }, remote -> {
                secret.setText("");
                client = remote.webdav; connection = remote.settings; versions = remote.names; haveListing = true;
                listLimit = 30; listScroll=0;
                notice = "连接已保存"; home();
            });
        });
        if (connection != null) action(config, "断开连接", false, () -> {
                GlassDialogs.show(GlassDialogs.builder(this).setTitle("断开 WebDAV 连接？")
                        .setMessage("清除本机保存的网盘凭据。远端备份将保留。")
                        .setNegativeButton("取消", null).setPositiveButton("断开", (dialog, which) -> {
                            work("正在清除连接…", () -> { DavConnection.clear(this); return true; }, done -> {
                                client = null; connection = null; versions = Collections.emptyList(); haveListing = false;
                                notice = "已断开网盘连接"; home();
                            });
                        }));
        });
        status(config);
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
        if (cloud && client == null) { setup(); return; }
        cloudExport=cloud; notice="";
        if (!VaultStore.isAuto(this)) { prepareBackup(cloud,new char[0]); return; }
        screen("export",cloud?"备份到网盘":"导出加密文件");
        LinearLayout form=group("设置备份口令");
        Ui.add(form,Ui.muted(this,"在另一台设备恢复时需要这次设置的口令。请将口令妥善保管。"),6);
        EditText first=field(form,"备份口令","至少 8 个字符","",true);
        EditText again=field(form,"确认口令","再次输入备份口令","",true);
        action(form,cloud?"加密并上传":"加密并选择保存位置",true,()->{
            if(first.length()<8){say("备份口令至少需要 8 个字符。");first.requestFocus();return;}
            char[] pass=inputPassword(first),verification=inputPassword(again);
            boolean matches=Arrays.equals(pass,verification);
            Arrays.fill(verification,'\0');
            if(!matches){Arrays.fill(pass,'\0');say("两次输入的口令不同，请再核对一次。");again.requestFocus();return;}
            first.setText("");again.setText("");
            prepareBackup(cloud,pass);
        });
        status(form);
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

    private static char[] inputPassword(EditText field) {
        int size = field.length();
        char[] chars = new char[size];
        field.getText().getChars(0, size, chars, 0);
        return chars;
    }

    private void restorePage() {
        screen("restore", "恢复加密备份");
        boolean existing = VaultStore.exists(this);
        LinearLayout form = group(restoreFile == null ? "从文件恢复" : WebDavClient.displayTime(restoreFile));
        Ui.add(form, Ui.muted(this, existing ? "与本机密码库合并。已有账号保留当前密码，备份中的其他版本加入历史。"
                : "将创建本机加密密码库。如需在打开时验证，可在设置中开启主密码。"), 6);
        EditText source = field(form, "备份口令", "旧版备份请填写当时的主密码", "", true);
        EditText local = existing && !VaultStore.isAuto(this)
                ? field(form, "本机主密码", "与备份口令相同可留空", "", true) : null;
        action(form, existing ? "解密并合并" : "恢复到本机", true, () -> {
            if (source.length() == 0) { say("请输入这份备份的口令。"); source.requestFocus(); return; }
            char[] sourcePass = inputPassword(source);
            char[] localPass = local == null ? new char[0] : local.length()==0 ? sourcePass.clone() : inputPassword(local);
            source.setText(""); if (local != null) local.setText("");
            final String file = restoreFile;
            final Uri uri = restoreUri;
            final WebDavClient current = client;
            work("正在读取并验证备份…", () -> {
                try {
                    byte[] encrypted;
                    if (uri != null) {
                        try (InputStream stream = getContentResolver().openInputStream(uri)) {
                            encrypted = WebDavClient.readLimited(stream, VaultStore.MAX_BYTES);
                        }
                    } else {
                        if (current == null || file == null) throw new IOException("请重新选择备份。");
                        encrypted = current.download(file);
                    }
                    return VaultStore.restore(this, encrypted, sourcePass, localPass);
                } finally { Arrays.fill(sourcePass, '\0'); Arrays.fill(localPass, '\0'); }
            }, count -> {
                restoreFile = null; restoreUri = null;
                notice = count == 0 ? "恢复完成，密码库已是最新" : "恢复完成，已加入 " + count + " 个版本";
                home();
            });
        });
        status(form);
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
        if (progress != null) progress.setVisibility(View.VISIBLE);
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

    private void idle() { busy = false; if (progress != null) progress.setVisibility(View.GONE); }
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
