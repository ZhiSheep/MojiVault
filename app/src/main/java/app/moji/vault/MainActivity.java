package app.moji.vault;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedCallback;

public final class MainActivity extends MojiActivity {
    private static final String[][] COMMANDS={
        {"vault","密码库","账号与历史版本","账号 账户 主密码 vault"},
        {"inbox","通知助手","统计与通知记录","消息 统计 广告 推广 通知"},
        {"remotePush","远程推送","Google 推送测试与设备注册","Firebase FCM 谷歌 远程 推送"},
        {"web","知识库","笔记与网页记录","网页 浏览 网站 网址 收藏 知识 笔记"},
        {"config","配置中心","规则文件与 AI 规范","AI JSON 规则 配置 导入 导出"},
        {"time","时间记录","日期与倒计时","日期 到期 会员 纪念日 倒计时 时间"},
        {"showcase","订阅日历","订阅、日历和账单","订阅 日历 票据 账单 钱包"},
        {"receipt","小票机","把一天的记录做成小票","小票 记录 打印 照片 使用"},
        {"content","微信读书","书架、划线与想法","微信 读书 书架 划线 阅读 笔记"},
        {"history","查找历史密码","按服务、时间或密码线索查找","版本 相似 模糊 历史"},
        {"scan","从截图保存账号","识别图片中的账号与密码","截图 图片 导入 OCR"},
        {"palette","主题外观","选择颜色与界面风格","主题 样式 外观"},
        {"shield","密码库验证","选择进入密码库的方式","安全 验证 解锁 主密码 免密"},
        {"backup","加密备份","WebDAV 与本地文件","备份 恢复 网盘 webdav"}
    };
    private String page="home";
    private int lastTheme,lastStyle;
    private boolean previewVault,foreground,resumedBefore;
    private String previousPage="";
    // Keep the in-flight indicator position when a rapid tab tap rebuilds the shell.
    private float navIndicator=Float.NaN;
    float navIndicatorStart(float fallback){return Float.isNaN(navIndicator)?fallback:navIndicator;}
    void rememberNavIndicator(float value){navIndicator=value;}
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile int noticeRevision,timeRevision,knowledgeRevision;
    private String noticeDestination="inbox",timeDestination="time",webDestination="web";
    private MainShellCompose shell;
    private HomeCardsCompose homeCompose;
    private String backPreviewSource,backPreviewTarget;
    private boolean platformBackPreview;
    private final OnBackPressedCallback systemBack=new OnBackPressedCallback(true){
        @Override public void handleOnBackStarted(BackEventCompat event){
            platformBackPreview=startBackPreview(event.getSwipeEdge()==BackEventCompat.EDGE_RIGHT);
        }
        @Override public void handleOnBackProgressed(BackEventCompat event){
            if(platformBackPreview)updateBackPreview(event.getProgress());
        }
        @Override public void handleOnBackCancelled(){
            boolean active=platformBackPreview;platformBackPreview=false;
            if(active)finishBackPreview(false);
        }
        @Override public void handleOnBackPressed(){
            boolean active=platformBackPreview;platformBackPreview=false;
            if(active){finishBackPreview(true);return;}
            setEnabled(false);
            try{MainActivity.this.onBackPressed();}finally{if(!isDestroyed())setEnabled(true);}
        }
    };
    private volatile int searchRevision;
    private LocalDate noticeDay;
    private final Runnable lookup=this::updateSearch;
    private final Runnable notificationChanged=this::refreshNotifications;
    private final Runnable refreshHome=()->{
        if(!foreground||!"home".equals(page))return;
        refresh();if(shell!=null&&!shell.currentQuery().isEmpty())updateSearch();
    };
    private final Runnable dateChanged=()->{if(!LocalDate.now().equals(noticeDay))refreshNotifications();refreshTime();scheduleDateRefresh();};

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getOnBackPressedDispatcher().addCallback(this,systemBack);
        if(saved!=null)page=saved.getString("page","home");
        draw();
        if(saved==null){sharedImage(getIntent());openReminder(getIntent());}
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);openReminder(intent);
    }
    private void openReminder(Intent intent){
        if(intent==null||!"subscription_reminder".equals(intent.getStringExtra("kind")))return;
        String event=intent.getStringExtra("event_id");
        if(VpsLink.INSTANCE.event(event)==null||!VpsLink.INSTANCE.allowsReminders(this))return;
        startActivity(new Intent(this,ShowcaseActivity.class).putExtra("reminder_event",event));
    }
    private void sharedImage(Intent incoming){
        if(incoming==null||!Intent.ACTION_SEND.equals(incoming.getAction())||incoming.getType()==null||!incoming.getType().startsWith("image/"))return;
        Object value=incoming.getParcelableExtra(Intent.EXTRA_STREAM);
        Uri uri=value instanceof Uri?(Uri)value:null;
        if(uri==null&&incoming.getClipData()!=null&&incoming.getClipData().getItemCount()>0)uri=incoming.getClipData().getItemAt(0).getUri();
        if(uri==null||!"content".equals(uri.getScheme()))return;
        Intent to=new Intent(this,VaultActivity.class).setAction(Intent.ACTION_SEND).setType(incoming.getType());
        to.putExtra("startAction","import").putExtra(Intent.EXTRA_STREAM,uri).setClipData(ClipData.newRawUri("image",uri));
        to.addFlags(incoming.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));startActivity(to);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("page",page);}
    @Override protected void onResume(){
        super.onResume();foreground=true;NotificationStore.watch(notificationChanged);
        if(lastTheme!=Ui.theme(this)||lastStyle!=Ui.style(this))draw();
        main.removeCallbacks(refreshHome);
        if(!resumedBefore||!Motion.enabled())refreshHome.run();
        else if("home".equals(page))main.postDelayed(refreshHome,230);
        resumedBefore=true;scheduleDateRefresh();
    }
    @Override protected void onPause(){foreground=false;platformBackPreview=false;if(shell!=null)shell.cancelBackPreview();GlassMenu.dismiss(this);main.removeCallbacks(dateChanged);main.removeCallbacks(refreshHome);main.removeCallbacks(lookup);searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;NotificationStore.unwatch(notificationChanged);super.onPause();}
    @Override protected void onDestroy(){if(shell!=null){shell.dispose();shell=null;}searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;main.removeCallbacks(lookup);main.removeCallbacks(dateChanged);main.removeCallbacks(refreshHome);io.shutdownNow();super.onDestroy();}
    private void scheduleDateRefresh(){
        main.removeCallbacks(dateChanged);if(!foreground||!"home".equals(page)||homeCompose==null)return;long now=System.currentTimeMillis();
        main.postDelayed(dateChanged,60_000-now%60_000+250);
    }
    private void start(Class<?> screen,String action){
        Intent i=new Intent(this,screen);if(action!=null)i.putExtra("startAction",action);startActivity(i);
    }
    private void go(String key){
        switch(key){
            case "home":case "tools":case "settings":case "appearance":route(key);break;
            case "vault": start(VaultActivity.class,null);break;
            case "history":start(VaultActivity.class,"history");break;
            case "scan":start(VaultActivity.class,"import");break;
            case "add":start(VaultActivity.class,"add");break;
            case "web":start(KnowledgeActivity.class,null);break;
            case "address":start(WebActivity.class,"address");break;
            case "bookmarks":start(KnowledgeActivity.class,null);break;
            case "inbox":start(NotificationsActivity.class,null);break;
            case "sources":start(NotificationsActivity.class,"settings");break;
            case "remotePush":start(RemotePushActivity.class,null);break;
            case "backup":start(BackupActivity.class,null);break;
            case "config":start(ConfigActivity.class,null);break;
            case "time":start(TimeActivity.class,null);break;
            case "showcase":start(ShowcaseActivity.class,null);break;
            case "receipt":start(ReceiptMachineActivity.class,null);break;
            case "content":start(ContentHubActivity.class,null);break;
            case "timeAdd":start(TimeActivity.class,"add");break;
            case "palette":route("appearance");break;
            case "moment":start(InspirationActivity.class,null);break;
            case "search":route("home");if(shell!=null)shell.requestSearch();break;
            case "shield":start(VaultAccessSettingsActivity.class,null);break;
        }
    }
    private void route(String next){
        if(next.equals(page))return;
        hideKeyboard();previousPage=page;page=next;
        if(shell!=null)shell.showPage(next);
        main.removeCallbacks(dateChanged);main.removeCallbacks(refreshHome);
        if("home".equals(page)){
            main.postDelayed(refreshHome,Motion.enabled()?230:0);scheduleDateRefresh();
        }else{noticeRevision++;timeRevision++;knowledgeRevision++;}
    }
    private void draw(){
        main.removeCallbacks(lookup);searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;
        MainShellCompose previous=shell;if(previous!=null)previous.cancelBackPreview();shell=null;
        noticeDestination="inbox";timeDestination="time";webDestination="web";lastTheme=Ui.theme(this);lastStyle=Ui.style(this);
        if(homeCompose==null)homeCompose=new HomeCardsCompose(
                ()->go(timeDestination),()->go(noticeDestination),()->go(webDestination),()->go("vault"));
        shell=new MainShellCompose(this,page,previousPage,lastStyle,lastTheme,homeCompose,
                this::go,this::searchChanged,
                value->{if(value!=lastStyle){Ui.style(this,value);draw();refresh();scheduleDateRefresh();}},
                value->{if(value!=lastTheme){Ui.theme(this,value);draw();refresh();scheduleDateRefresh();}},
                previewVault,value->previewVault=value);
        FrameLayout root=new FrameLayout(this);
        root.addView(shell.getContent(),new FrameLayout.LayoutParams(-1,-1));
        root.addView(shell.getChrome(),new FrameLayout.LayoutParams(-1,-1));
        MainShellCompose current=shell;
        root.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            android.view.WindowInsets insets=view.getRootWindowInsets();
            boolean keyboard=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
            if(current==shell)current.setNavigationVisible(!keyboard);
        });
        Ui.window(this,root);
        if(previous!=null)previous.dispose();
    }
    private void searchChanged(String term){
        searchRevision++;main.removeCallbacks(lookup);main.postDelayed(lookup,100);
    }
    private void updateSearch(){
        MainShellCompose target=shell;
        if(target==null||!"home".equals(page))return;
        String term=target.currentQuery().trim();
        java.util.ArrayList<MainSearchRow> matches=new java.util.ArrayList<>();
        if(term.isEmpty()){target.updateResults(matches);return;}
        String lower=term.toLowerCase(Locale.ROOT);
        for(String[] cmd:COMMANDS)if((cmd[1]+cmd[2]+cmd[3]).toLowerCase(Locale.ROOT).contains(lower))
            matches.add(new MainSearchRow(cmd[0],cmd[1],cmd[2],()->{hideKeyboard();go(cmd[0]);}));
        String lookupTerm=term.substring(0,Math.min(256,term.length()));
        matches.add(new MainSearchRow("vault","在密码库中查找","搜索“"+lookupTerm+"”",()->{
            hideKeyboard();startActivity(new Intent(this,VaultActivity.class).putExtra("startAction","lookup").putExtra("lookupQuery",lookupTerm));}));
        target.updateResults(new java.util.ArrayList<>(matches));
        int ticket=++searchRevision;io.execute(()->{
            if(ticket!=searchRevision)return;
            try{List<Bookmarks.Row> found=Bookmarks.get(this).rows(lookupTerm,"",8);if(ticket!=searchRevision)return;
                List<NotesStore.Row> notes=NotesStore.get(this).rows(lookupTerm,"",8);runOnUiThread(()->{
                    if(ticket!=searchRevision||target!=shell||isDestroyed())return;
                    for(NotesStore.Row r:notes)matches.add(new MainSearchRow("book-open-text",r.title,"笔记 · "+r.folder,()->{
                        hideKeyboard();startActivity(new Intent(this,KnowledgeActivity.class).putExtra(KnowledgeActivity.EXTRA_OPEN_KIND,"note").putExtra(KnowledgeActivity.EXTRA_OPEN_ID,r.id));}));
                    for(Bookmarks.Row r:found)matches.add(new MainSearchRow("globe",r.title,"网页 · "+r.folder,()->{hideKeyboard();WebOpener.open(this,r.url);}));
                    target.updateResults(new java.util.ArrayList<>(matches));
                });}catch(RuntimeException ignored){}
        });
    }
    private void refresh(){refreshNotifications();refreshTime();refreshKnowledge();}
    private void refreshNotifications(){
        if(!foreground||!"home".equals(page)||homeCompose==null||io.isShutdown())return;
        int ticket=++noticeRevision;LocalDate day=LocalDate.now();noticeDay=day;
        io.execute(()->{
            if(ticket!=noticeRevision)return;
            try{
                NotificationStore.Stats stats=NotificationStore.get(this).stats(day);
                boolean permission=InboxListener.authorized(this);
                int selected=0;
                for(String pkg:NotificationRules.packages(this)){
                    if(!NotificationRules.OFF.equals(NotificationRules.options(this,pkg).mode))selected++;
                }
                String status,action,destination;
                if(!permission){
                    status="通知访问未开启";action="开启通知";destination="sources";
                }else if(selected==0){
                    status="尚未选择记录的应用";action="选择来源";destination="sources";
                }else if(!InboxListener.connected){
                    status="等待通知服务连接";action="查看设置";destination="sources";
                }else{
                    status=stats.total==0?"已选择 "+selected+" 个应用":stats.apps.size()+" 个应用有通知";
                    action="查看统计";destination="inbox";
                }
                String currentStatus=status,currentAction=action,currentDestination=destination;
                runOnUiThread(()->{
                    if(ticket!=noticeRevision||homeCompose==null)return;
                    noticeDestination=currentDestination;
                    homeCompose.updateNotification(String.valueOf(stats.total),currentStatus,
                            "通知概览，"+stats.total+" 条通知，"+currentStatus+"，"+currentAction,stats.hours);
                });
            }catch(RuntimeException problem){
                runOnUiThread(()->{if(ticket==noticeRevision&&homeCompose!=null)homeCompose.updateNotificationSource("统计暂时不可用");});
            }
        });
    }
    private void refreshTime(){
        if(!foreground||!"home".equals(page)||homeCompose==null||io.isShutdown())return;
        int ticket=++timeRevision;LocalDate day=LocalDate.now();
        io.execute(()->{
            if(ticket!=timeRevision)return;
            try{
                List<DateRecords.Row> dates=DateRecords.get(this).all(day);
                java.time.Instant now=java.time.Instant.now(),earliest=null;java.time.ZoneId zone=java.time.ZoneId.systemDefault();
                DateRecords.Row nearest=null,startedAnniversary=null;LocalDate nearestDate=null;
                java.time.Instant latestAnniversaryStart=null;
                for(DateRecords.Row row:dates){
                    boolean anniversary=row.kind==DateRecords.ANNIVERSARY;
                    LocalDate due=anniversary?row.anchor:DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,zone);
                    java.time.Instant boundary=anniversary?(row.timeMinute<0?due.atStartOfDay(zone).toInstant():DateMath.at(due,row.timeMinute,zone)):
                            DateMath.boundary(due,row.timeMinute,zone);
                    if(anniversary&&!now.isBefore(boundary)){
                        if(latestAnniversaryStart==null||boundary.isAfter(latestAnniversaryStart)){startedAnniversary=row;latestAnniversaryStart=boundary;}
                        continue;
                    }
                    if(!now.isBefore(boundary))continue;
                    if(earliest==null||boundary.isBefore(earliest)){nearest=row;nearestDate=due;earliest=boundary;}
                }
                boolean alreadyStarted=nearest==null&&startedAnniversary!=null;
                DateRecords.Row next=alreadyStarted?startedAnniversary:nearest;
                LocalDate due=alreadyStarted?startedAnniversary.anchor:nearestDate;
                java.time.Instant boundary=alreadyStarted?latestAnniversaryStart:earliest;
                runOnUiThread(()->{
                    if(ticket!=timeRevision||homeCompose==null)return;
                    if(next==null){
                        timeDestination=dates.isEmpty()?"timeAdd":"time";
                        homeCompose.updateTime(dates.isEmpty()?"记录一个重要的日子":"暂无进行中的时间",
                                dates.isEmpty()?"日期、纪念日与倒计时":"查看已经过的时间","","",
                                "时间记录，"+(dates.isEmpty()?"添加记录":"查看历史"));
                    }else{
                        long days=java.time.temporal.ChronoUnit.DAYS.between(day,due);
                        String time=next.timeMinute<0?"":String.format(Locale.ROOT,"  %02d:%02d",next.timeMinute/60,next.timeMinute%60);
                        String caption=due.format(DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日"))+time+
                                (next.kind==DateRecords.ANNIVERSARY?" · 纪念日":next.cycle==DateMath.ONCE?"":" · 推算");
                        String number,unit;
                        if(alreadyStarted){
                            AnniversaryMath.Span span=AnniversaryMath.since(next.anchor,next.timeMinute,now,zone);
                            number=Long.toString(span.days);unit="天 · 已过";
                        }else if(next.timeMinute>=0&&java.time.Duration.between(now,boundary).toMinutes()<24*60){
                            long minutes=Math.max(1,java.time.Duration.between(now,boundary).toMinutes()+1);
                            number=Long.toString(minutes<60?minutes:(minutes+59)/60);unit=minutes<60?"分钟后":"小时后";
                        }else{number=Long.toString(days);unit=days==0?"就是今天":"天后";}
                        timeDestination="time";
                        homeCompose.updateTime(next.name,caption,number,unit,"时间记录，"+next.name+"，"+number+unit);
                    }
                });
            }catch(RuntimeException problem){runOnUiThread(()->{if(ticket==timeRevision&&homeCompose!=null){timeDestination="time";homeCompose.updateTimeCaption("日期暂时不可用");}});}
        });
    }
    private void refreshKnowledge(){
        if(!foreground||!"home".equals(page)||homeCompose==null||io.isShutdown())return;
        int ticket=++knowledgeRevision;
        io.execute(()->{
            if(ticket!=knowledgeRevision)return;
            try{int saved=Bookmarks.count(this)+NotesStore.count(this);runOnUiThread(()->{
                if(ticket!=knowledgeRevision||homeCompose==null)return;
                webDestination=saved>0?"bookmarks":"web";
                homeCompose.updateKnowledge(String.valueOf(saved),saved>0?"查看笔记和网页":"还没有记录",
                        "知识库，"+saved+" 条，"+(saved>0?"查看记录":"添加记录"));
            });}catch(RuntimeException problem){runOnUiThread(()->{if(ticket==knowledgeRevision&&homeCompose!=null)homeCompose.updateKnowledgeCaption("知识库暂时不可用");});}
        });
    }
    private void hideKeyboard(){
        if(shell==null)return;
        InputMethodManager ime=getSystemService(InputMethodManager.class);
        if(ime!=null)ime.hideSoftInputFromWindow(shell.getContent().getWindowToken(),0);
        shell.dismissKeyboard();
    }
    @Override protected boolean previewRootOnBack(){return !"home".equals(page)||shell==null||shell.currentQuery().isEmpty();}
    @Override protected boolean startBackPreview(boolean fromRight){
        if(!Motion.enabled()||shell==null||"home".equals(page)||GlassMenu.showing(this))return false;
        backPreviewSource=page;backPreviewTarget="appearance".equals(page)?"settings":"home";
        hideKeyboard();shell.startBackPreview(backPreviewTarget,fromRight);return true;
    }
    @Override protected void updateBackPreview(float progress){if(shell!=null)shell.updateBackPreview(progress);}
    @Override protected void finishBackPreview(boolean commit){
        if(platformBackPreview&&!commit)return;
        MainShellCompose current=shell;String source=backPreviewSource,target=backPreviewTarget;
        if(current!=null)current.finishBackPreview(commit,()->{if(foreground&&current==shell&&source.equals(page))route(target);});
    }
    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this))return;
        if("home".equals(page)&&shell!=null&&!shell.currentQuery().isEmpty()){shell.clearSearch();}
        else if("appearance".equals(page))route("settings");else if(!"home".equals(page))route("home");else super.onBackPressed();
    }
}
