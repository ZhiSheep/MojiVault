package app.moji.vault;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

public final class NotificationsActivity extends MojiActivity {
    private enum Page { STATS, LOG, SETTINGS, SCOPE, APP, STORAGE }
    private static final int EXPORT_NOTIFICATIONS=591,EXPORT_COMPRESSED=592;
    private static final ExecutorService STORAGE_IO=Executors.newSingleThreadExecutor();
    private static final ExecutorService RECONNECT_IO=Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean EXPORT_BUSY=new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean RETENTION_BUSY=new java.util.concurrent.atomic.AtomicBoolean();
    private Page page=Page.STATS, settingsOrigin=Page.STATS, scopeOrigin=Page.SETTINGS;
    private Page renderedPage;private boolean transitionScreen;
    private LocalDate day=LocalDate.now(),priorDay=day;
    private boolean priorWeek;
    private String priorSource="";
    private boolean week,drilled,resumedBefore,scopeDirect,appDirect,animateChart,loadingSourcePicker,reconnecting;
    private int hour=-1,limit=40;
    private volatile int generation;
    private int reconnectTicket;
    private String source="",query="",filter="",editingPackage="";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Future<?> request;
    private LinearLayout content,results;
    private NoticeViews ui;
    private NotificationSourcesCompose sourceScreen;
    private Dialog detail;
    private final Map<String,String> names=new LinkedHashMap<>();
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm"), TIME=DateTimeFormatter.ofPattern("HH:mm:ss"), DATE=DateTimeFormatter.ofPattern("M月d日"), STAMP=DateTimeFormatter.ofPattern("M月d日 HH:mm:ss");
    private boolean lastConnected;
    private final Runnable reconnectFinished=this::finishReconnect;
    private final Runnable live=()->{
        if(isFinishing()||isDestroyed())return;
        if(reconnecting&&InboxListener.connected){main.removeCallbacks(reconnectFinished);finishReconnect();return;}
        if(page==Page.SCOPE&&sourceScreen!=null)sourceScreen.connection(InboxListener.authorized(this),InboxListener.connected);
        else if((page==Page.STATS||page==Page.LOG)&&results!=null&&(day.equals(LocalDate.now())||lastConnected!=InboxListener.connected))load();
    };
    private final Runnable delayedSearch=this::load;
    private final Runnable exportPoll=new Runnable(){public void run(){
        if(page!=Page.STORAGE||isDestroyed()||isFinishing())return;
        if(EXPORT_BUSY.get()||RETENTION_BUSY.get())main.postDelayed(this,1000);else show();
    }};
    private Runnable delayedScopeSearch;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);SecurityWindow.apply(this,getWindow());ui=new NoticeViews(this);
        if(b!=null){
            try{page=Page.valueOf(b.getString("page","STATS"));settingsOrigin=Page.valueOf(b.getString("settingsOrigin","STATS"));scopeOrigin=Page.valueOf(b.getString("scopeOrigin","SETTINGS"));day=LocalDate.parse(b.getString("day",day.toString()));}catch(IllegalArgumentException ignored){}
            scopeDirect=b.getBoolean("scopeDirect");
            appDirect=b.getBoolean("appDirect");
            week=b.getBoolean("week");drilled=b.getBoolean("drilled");hour=b.getInt("hour",-1);source=b.getString("source","");filter=b.getString("filter","");editingPackage=b.getString("app","");priorDay=LocalDate.parse(b.getString("priorDay",day.toString()));priorWeek=b.getBoolean("priorWeek");priorSource=b.getString("priorSource","");
        }else if("settings".equals(getIntent().getStringExtra("startAction"))){page=Page.SCOPE;scopeDirect=true;}
        else if("source".equals(getIntent().getStringExtra("startAction"))){
            String pkg=getIntent().getStringExtra("sourcePackage");
            if(NotificationRules.isPackage(pkg)&&!pkg.equals(getPackageName())){page=Page.APP;editingPackage=pkg;appDirect=true;}
        }
        show();
    }
    @Override protected void onResume(){
        super.onResume();SecurityWindow.apply(this,getWindow());NotificationStore.watch(live);
        if(resumedBefore){if(page==Page.SCOPE||page==Page.APP||page==Page.SETTINGS||page==Page.STORAGE)show();else load();}
        resumedBefore=true;
    }
    @Override protected void onPause(){GlassCalendar.dismiss(this);GlassMenu.dismiss(this);NotificationStore.unwatch(live);main.removeCallbacks(delayedSearch);main.removeCallbacks(exportPoll);main.removeCallbacks(reconnectFinished);reconnecting=false;reconnectTicket++;cancelScopeSearch();generation++;if(request!=null){request.cancel(true);request=null;}super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("page",page.name());b.putString("settingsOrigin",settingsOrigin.name());b.putString("scopeOrigin",scopeOrigin.name());b.putBoolean("scopeDirect",scopeDirect);b.putBoolean("appDirect",appDirect);b.putString("day",day.toString());
        b.putBoolean("week",week);b.putBoolean("drilled",drilled);b.putInt("hour",hour);b.putString("source",source);b.putString("filter",filter);b.putString("app",editingPackage);b.putString("priorDay",priorDay.toString());b.putBoolean("priorWeek",priorWeek);b.putString("priorSource",priorSource);
    }
    @Override protected void onDestroy(){main.removeCallbacks(delayedSearch);cancelScopeSearch();generation++;io.shutdownNow();if(detail!=null)detail.dismiss();super.onDestroy();}
    private void cancelScopeSearch(){if(delayedScopeSearch!=null)main.removeCallbacks(delayedScopeSearch);delayedScopeSearch=null;}
    @Override public void onBackPressed(){
        if(GlassCalendar.dismiss(this)||GlassMenu.dismiss(this))return;
        if(page==Page.APP){if(appDirect)finish();else{page=Page.SCOPE;show();}return;}
        if(page==Page.SCOPE){if(scopeDirect)finish();else{page=scopeOrigin;show();}return;}
        if(page==Page.STORAGE){page=Page.SETTINGS;show();return;}
        if(page==Page.SETTINGS){page=settingsOrigin;show();return;}
        if(page==Page.LOG&&drilled){drilled=false;hour=-1;query="";day=priorDay;week=priorWeek;source=priorSource;page=Page.STATS;show();return;}
        super.onBackPressed();
    }
    private int dp(int n){return Ui.dp(this,n);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void add(LinearLayout parent,View v,int top){Ui.add(parent,v,top);}
    private String name(String pkg){
        String cached=names.get(pkg);if(cached!=null)return cached;
        try{String n=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();names.put(pkg,n);return n;}
        catch(android.content.pm.PackageManager.NameNotFoundException ignored){names.put(pkg,pkg);return pkg;}
    }
    private String when(long t,DateTimeFormatter f){return f.format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()));}
    private String date(LocalDate d){return d.equals(LocalDate.now())?"今天":DATE.format(d);}
    private String span(){return week?DATE.format(day.minusDays(6))+" – "+DATE.format(day):DATE.format(day);}
    private void next(Page p){if(page==p)return;if(p==Page.SCOPE){scopeOrigin=page;scopeDirect=false;page=p;show();return;}drilled=false;hour=-1;page=p;show();}
    private void settings(){settingsOrigin=page;page=Page.SETTINGS;show();}
    private void drill(String pkg,Integer slot,LocalDate single){
        if(page==Page.STATS){priorDay=day;priorWeek=week;priorSource=source;drilled=true;}
        source=pkg;query="";limit=40;hour=slot==null?-1:slot;
        if(single!=null){day=single;week=false;}
        page=Page.LOG;show();
    }
    private void show(){
        transitionScreen=renderedPage!=null&&renderedPage!=page;renderedPage=page;
        generation++;if(request!=null)request.cancel(true);main.removeCallbacks(delayedSearch);main.removeCallbacks(exportPoll);cancelScopeSearch();results=null;sourceScreen=null;
        if(page==Page.STATS)animateChart=true;
        if(page==Page.APP){content=notificationScreen("来源设置",false);appSettings();return;}
        if(page==Page.STORAGE){content=notificationScreen("通知存储",false);storage();return;}
        if(page==Page.SCOPE){content=notificationScreen("记录来源",false);scope();return;}
        if(page==Page.SETTINGS){content=notificationScreen("通知设置",false);settingsBody();return;}
        content=mainScreen();
        add(content,NotificationHeaderCompose.controls(this,page==Page.LOG,query,(week?span():date(day))+" · "+(source.isEmpty()?"全部应用":name(source)),hour>=0?range(hour):""),0);
        results=ui.col();add(content,results,0);load();
    }
    private LinearLayout mainScreen(){
        return notificationScreen("通知助手",true);
    }
    private LinearLayout notificationScreen(String title,boolean settings){
        LinearLayout frame=ui.col();frame.addView(NotificationHeaderCompose.header(this,title,settings),new LinearLayout.LayoutParams(-1,-2));
        LinearLayout body=Ui.contentScroll(this,frame);Ui.window(this,frame,transitionScreen);return body;
    }
    private void settingsBody(){
        add(content,NotificationSettingsCompose.settings(this,week,date(day),source.isEmpty()?"全部应用":name(source),retentionLabel(NotificationStore.retentionDays(this))),0);
    }
    private static String retentionLabel(int days){return days==0?"永久":days==365?"1 年":days+" 天";}
    private void storage(){
        boolean exporting=EXPORT_BUSY.get(),busy=exporting||RETENTION_BUSY.get();
        add(content,NotificationSettingsCompose.storage(this,NotificationStore.retentionDays(this),exporting,busy),0);
        if(busy)main.postDelayed(exportPoll,1000);
    }
    private void chooseRetention(int oldValue,int newValue){
        if(newValue!=0&&(oldValue==0||newValue<oldValue)){
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("缩短正文保存时间？")
                .setMessage("超过 "+retentionLabel(newValue)+"的通知正文及更新记录会被清理，无法恢复。统计数量会保留。")
                .setNegativeButton("取消",null).setPositiveButton("确认更改",(dialog,which)->saveRetention(oldValue,newValue)));
        }else saveRetention(oldValue,newValue);
    }
    private void saveRetention(int expected,int value){
        if(EXPORT_BUSY.get()||!RETENTION_BUSY.compareAndSet(false,true)){toast("请等待当前操作完成");return;}
        Context app=getApplicationContext();
        Handler callback=main;java.lang.ref.WeakReference<NotificationsActivity> owner=new java.lang.ref.WeakReference<>(this);
        if(page==Page.STORAGE)show();
        STORAGE_IO.submit(()->{
            String outcome;
            try{if(NotificationStore.retentionDays(app)!=expected)outcome="保存时间已变化，请重新选择";
                else{NotificationStore.setRetentionDays(app,value);outcome="保存时间已更新";}}
            catch(RuntimeException ex){outcome="保存时间更新失败，请检查当前设置";}
            finally{RETENTION_BUSY.set(false);}
            String result=outcome;
            callback.post(()->{NotificationsActivity activity=owner.get();if(activity!=null&&!activity.isDestroyed()&&!activity.isFinishing()){
                activity.toast(result);if(activity.page==Page.STORAGE)activity.show();}else Toast.makeText(app,result,Toast.LENGTH_LONG).show();});
        });
    }
    private void chooseExport(boolean compressed){
        if(EXPORT_BUSY.get()||RETENTION_BUSY.get()){toast("请等待当前操作完成");return;}
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(compressed?"application/gzip":"application/x-ndjson")
            .putExtra(Intent.EXTRA_TITLE,compressed?"moji-notifications.jsonl.gz":"moji-notifications.jsonl");
        try{startActivityForResult(intent,compressed?EXPORT_COMPRESSED:EXPORT_NOTIFICATIONS);}catch(ActivityNotFoundException ex){toast("此设备没有可用的文件选择器");}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if((requestCode!=EXPORT_NOTIFICATIONS&&requestCode!=EXPORT_COMPRESSED)||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        if(RETENTION_BUSY.get()||!EXPORT_BUSY.compareAndSet(false,true)){toast("请等待当前操作完成");return;}
        Uri target=data.getData();boolean compressed=requestCode==EXPORT_COMPRESSED;if(page==Page.STORAGE)show();
        Context app=getApplicationContext();
        Handler callback=main;java.lang.ref.WeakReference<NotificationsActivity> owner=new java.lang.ref.WeakReference<>(this);
        STORAGE_IO.submit(()->{
            boolean complete=false;
            try{
                java.io.OutputStream raw=app.getContentResolver().openOutputStream(target,"wt");
                if(raw==null)throw new java.io.IOException("无法写入文件");
                java.io.OutputStream out;
                try{out=compressed?new java.util.zip.GZIPOutputStream(raw,65536):raw;}
                catch(java.io.IOException ex){try{raw.close();}catch(java.io.IOException ignored){}throw ex;}
                try(out){NotificationExport.write(app,out);out.flush();}
                complete=true;
            }catch(Exception ex){/* A provider may return an existing file; never delete it here. */}
            finally{EXPORT_BUSY.set(false);}
            final boolean success=complete;
            callback.post(()->{NotificationsActivity activity=owner.get();if(activity!=null&&!activity.isDestroyed()&&!activity.isFinishing()){
                activity.toast(success?"通知数据已导出":"导出失败，请检查并删除不完整的文件");if(activity.page==Page.STORAGE)activity.show();}
                else Toast.makeText(app,success?"通知数据已导出":"导出失败，请检查并删除不完整的文件",Toast.LENGTH_LONG).show();});
        });
    }
    private void pickDay(){
        GlassCalendar.show(this,null,day,LocalDate.of(1900,1,1),LocalDate.now(),value->{day=value;limit=40;show();});
    }
    private void pickSource(){
        if(loadingSourcePicker)return;
        loadingSourcePicker=true;int ticket=generation;
        io.submit(()->{
            try{
                Set<String> packages=NotificationStore.get(this).knownPackages();
                main.post(()->{loadingSourcePicker=false;if(ticket==generation&&!isDestroyed()&&!isFinishing()&&page==Page.SETTINGS)showSourcePicker(packages);});
            }catch(RuntimeException ex){main.post(()->{loadingSourcePicker=false;if(ticket==generation&&!isDestroyed()&&!isFinishing())toast("应用来源暂时无法读取");});}
        });
    }
    private void showSourcePicker(Set<String> packages){
        List<String> choices=new ArrayList<>(packages);
        for(String pkg:NotificationRules.packages(this))if(!choices.contains(pkg))choices.add(pkg);
        if(!source.isEmpty()&&!choices.contains(source))choices.add(source);
        choices.sort(Comparator.comparing(this::name,String.CASE_INSENSITIVE_ORDER));choices.add(0,"");
        String[] labels=new String[choices.size()];for(int i=0;i<choices.size();i++)labels[i]=i==0?"全部应用":name(choices.get(i));
        GlassDialogs.show(GlassDialogs.builder(this).setTitle("筛选应用").setSingleChoiceItems(labels,choices.indexOf(source),(d,w)->{
            d.dismiss();source=choices.get(w);limit=40;show();
        }).setNeutralButton("管理记录来源",(d,w)->next(Page.SCOPE)));
    }
    private static String range(int h){return String.format(Locale.ROOT,"%02d:00–%02d:59",h,h+2);}
    static class Report{
        int total,summaries,previous;
        final int[] bins;
        final Map<String,Integer> apps=new LinkedHashMap<>();
        List<NotificationStore.Item> records;
        Report(boolean wk){bins=new int[wk?7:8];}
    }
    private void load(){
        if(results==null||isDestroyed())return;
        int ticket=++generation,take=limit,slot=hour;Page current=page;String pkg=source,term=query;boolean wk=week;LocalDate selected=day;
        if(request!=null)request.cancel(true);
        request=io.submit(()->{
            try{
                NotificationStore store=NotificationStore.get(this);store.prune();Report r=new Report(wk);
                LocalDate first=wk?selected.minusDays(6):selected;
                for(int i=0;i<(wk?7:1);i++){
                    if(Thread.currentThread().isInterrupted())return;
                    NotificationStore.Stats s=store.stats(first.plusDays(i),pkg);
                    r.total+=s.total;r.summaries+=s.summaries;
                    for(Map.Entry<String,Integer> e:s.apps.entrySet())r.apps.merge(e.getKey(),e.getValue(),Integer::sum);
                    if(wk)r.bins[i]=s.total;
                    else for(int h=0;h<24;h++)r.bins[h/3]+=s.hours[h];
                }
                if(current==Page.STATS&&!wk)r.previous=store.stats(selected.minusDays(1),pkg).total;
                long from=NotificationStore.start(first),end=NotificationStore.start(selected.plusDays(1));
                if(!wk&&current==Page.LOG&&slot>=0){
                    ZoneId zone=ZoneId.systemDefault();from=selected.atTime(slot,0).atZone(zone).toInstant().toEpochMilli();
                    end=slot+3==24?end:selected.atTime(slot+3,0).atZone(zone).toInstant().toEpochMilli();
                }
                r.records=store.items(from,end,pkg,current==Page.LOG?term:"",current==Page.LOG?take+1:4);
                main.post(()->{if(ticket!=generation||isDestroyed()||isFinishing())return;lastConnected=InboxListener.connected;results.removeAllViews();
                    if(current==Page.STATS){
                        boolean configured=false;for(String p:NotificationRules.packages(this))if(!NotificationRules.OFF.equals(NotificationRules.options(this,p).mode)){configured=true;break;}
                        add(results,NotificationBody.statistics(this,r,day,week,source,InboxListener.authorized(this),InboxListener.connected,configured,animateChart),0);animateChart=false;
                    }else add(results,NotificationBody.records(this,r,take,hour,query,retentionLabel(NotificationStore.retentionDays(this))),0);
                });
            }catch(RuntimeException ex){main.post(()->{if(ticket==generation&&!isDestroyed()){results.removeAllViews();add(results,Ui.muted(this,"本机通知记录暂时无法读取。"),18);}});}
        });
    }
    String notificationName(String pkg){return name(pkg);}
    void notificationAccess(){access();}
    void notificationReconnect(){
        if(!InboxListener.authorized(this)){access();return;}
        if(reconnecting){toast("正在重新连接");return;}
        if(InboxListener.connected){if(page==Page.SCOPE&&sourceScreen!=null)sourceScreen.connection(true,true);return;}
        reconnecting=true;if(sourceScreen!=null)sourceScreen.reconnecting(true);toast("正在重新连接通知服务");
        int ticket=++reconnectTicket;main.postDelayed(reconnectFinished,6000);
        Context app=getApplicationContext();Handler handler=main;
        java.lang.ref.WeakReference<NotificationsActivity> target=new java.lang.ref.WeakReference<>(this);
        RECONNECT_IO.execute(()->{
            boolean requested=InboxListener.reconnectManually(app);
            handler.post(()->{NotificationsActivity activity=target.get();
                if(activity==null||activity.isFinishing()||activity.isDestroyed()||!activity.reconnecting||activity.reconnectTicket!=ticket)return;
                if(!requested){activity.main.removeCallbacks(activity.reconnectFinished);activity.finishReconnect();}
            });
        });
    }
    private void finishReconnect(){
        if(!reconnecting)return;reconnecting=false;
        if(isFinishing()||isDestroyed())return;
        boolean authorized=InboxListener.authorized(this),connected=InboxListener.connected;
        if(page==Page.SCOPE&&sourceScreen!=null){sourceScreen.reconnecting(false);sourceScreen.connection(authorized,connected);}
        else if(page==Page.STATS||page==Page.LOG)load();
        if(connected)toast("通知服务已连接");
        else toast("暂未连接，请在系统通知访问设置中关闭后重新开启");
    }
    void notificationScope(){next(Page.SCOPE);}
    void notificationOpenRecord(NotificationStore.Item item){loadDetail(item);}
    void notificationDrillApp(String pkg){drill(pkg,null,null);}
    void notificationViewAll(){drill(source,null,null);}
    void notificationSelectChart(int index){if(week)drill(source,null,day.minusDays(6-index));else drill(source,index*3,null);}
    void notificationClearFilters(){source="";query="";day=LocalDate.now();week=true;hour=-1;show();}
    void notificationMore(){limit+=40;load();}
    boolean notificationRecentError(){return getSharedPreferences("notification-health",0).getLong("errorTime",0)>System.currentTimeMillis()-86_400_000L;}
    void notificationPeriod(int value){boolean selected=value==1;if(week!=selected){week=selected;hour=-1;limit=40;show();}}
    void notificationPickDay(){pickDay();}
    void notificationPickSource(){pickSource();}
    void notificationSelectTab(int selected){next(selected==0?Page.STATS:Page.LOG);}
    void notificationSearchChanged(String value){query=value;limit=40;main.removeCallbacks(delayedSearch);main.postDelayed(delayedSearch,220);}
    void notificationClearHour(){hour=-1;show();}
    void notificationStorage(){next(Page.STORAGE);}
    void notificationReminders(){startActivity(new Intent(this,SelectiveRemindersActivity.class));}
    void notificationReminderFromRecord(NotificationStore.Item item,String title){
        Intent intent=new Intent(this,SelectiveRemindersActivity.class).putExtra("package",item.pkg);
        if(title!=null&&!title.isBlank()&&!title.equals("敏感通知")&&!title.equals("内容暂时无法读取"))intent.putExtra("title",title);
        startActivity(intent);
    }
    void notificationRetention(int oldValue,int newValue){if(RETENTION_BUSY.get()||EXPORT_BUSY.get()){toast("请等待当前操作完成");return;}chooseRetention(oldValue,newValue);}
    void notificationExport(boolean compressed){chooseExport(compressed);}
    private void loadDetail(NotificationStore.Item item){
        Page origin=page;
        io.submit(()->{NotificationStore.HistoryPage slice=NotificationStore.get(this).history(item,0,0);
            main.post(()->{if(isDestroyed()||isFinishing()||page!=origin)return;if(slice.lines.isEmpty()){toast("此记录的正文已清理");return;}showDetail(item,slice);});
        });
    }
    private void sheetSize(Window window,boolean expanded){
        Rect available=getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean landscape=available.width()>available.height();
        int height=expanded?Math.round(available.height()*.92f)
                :Math.min(dp(710),Math.round(available.height()*(landscape?.88f:.73f)));
        window.setLayout(Math.min(available.width(),dp(680)),height);
    }
    private void showDetail(NotificationStore.Item item,NotificationStore.HistoryPage initial){
        if(detail!=null)detail.dismiss();
        androidx.activity.ComponentDialog sheet=new androidx.activity.ComponentDialog(this);detail=sheet;
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean[] expanded={false};
        NotificationDetailCompose visual=new NotificationDetailCompose(this,item,initial,sheet::dismiss,()->{
            Window window=sheet.getWindow();if(window!=null){expanded[0]=!expanded[0];sheetSize(window,expanded[0]);}
        });
        sheet.setContentView(visual.getView());sheet.setOnDismissListener(d->{if(detail==sheet)detail=null;});
        Window w=sheet.getWindow();if(w==null)return;
        SecurityWindow.apply(this,w);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setBackgroundDrawable(Ui.shape(this,Color.TRANSPARENT,29));
        w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);w.setDimAmount(.44f);w.setDecorFitsSystemWindows(false);
        w.setNavigationBarColor(Color.TRANSPARENT);w.setNavigationBarContrastEnforced(false);
        if(Build.VERSION.SDK_INT>=31&&getWindowManager().isCrossWindowBlurEnabled())w.setBackgroundBlurRadius(dp(16));
        sheetSize(w,false);sheet.show();
        WindowInsetsController bars=w.getDecorView().getWindowInsetsController();
        int light=WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(bars!=null)bars.setSystemBarsAppearance(Color.luminance(Ui.surface(this))>.5f?light:0,light);
    }
    void notificationOpenSettings(){settings();}
    void notificationLoadHistory(NotificationStore.Item item,int offset,long newestId,NotificationDetailCompose visual){
        Dialog active=detail;
        io.submit(()->{try{NotificationStore.HistoryPage page=NotificationStore.get(this).history(item,offset,newestId);
            main.post(()->{if(active!=null&&detail==active&&active.isShowing()&&!isDestroyed())visual.update(page);});
        }catch(RuntimeException error){main.post(()->{if(active!=null&&detail==active&&active.isShowing()&&!isDestroyed()){visual.failed();toast("通知历史暂时无法读取");}});}});
    }
    private void access(){
        NotificationAccess.open(this);
    }
    void notificationAppInfo(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(android.content.ActivityNotFoundException|SecurityException unavailable){toast("请在系统设置中打开墨记的应用信息");}
    }
    private void scope(){
        NotificationSourcesCompose sourceScreen=new NotificationSourcesCompose(this,filter,InboxListener.authorized(this),InboxListener.connected,NotificationRules.adsEnabled(this));
        this.sourceScreen=sourceScreen;sourceScreen.reconnecting(reconnecting);add(content,sourceScreen.getView(),0);int ticket=generation;
        io.submit(()->{
            if(ticket!=generation)return;
            try{
                Map<String,String> installed=new LinkedHashMap<>();Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo info:getPackageManager().queryIntentActivities(launcher,0)){
                    if(ticket!=generation||Thread.currentThread().isInterrupted())return;
                    if(info.activityInfo!=null&&!getPackageName().equals(info.activityInfo.packageName))installed.put(info.activityInfo.packageName,info.loadLabel(getPackageManager()).toString());
                }
                Set<String> old=NotificationStore.get(this).knownPackages();old.addAll(NotificationRules.packages(this));
                for(String p:old){if(ticket!=generation||Thread.currentThread().isInterrupted())return;if(!installed.containsKey(p)){
                    try{installed.put(p,getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p,0)).toString());}
                    catch(android.content.pm.PackageManager.NameNotFoundException e){installed.put(p,p);}
                }}
                List<String> keys=new ArrayList<>(installed.keySet());Set<String> selected=new HashSet<>();int on=0;
                for(String p:keys){if(ticket!=generation||Thread.currentThread().isInterrupted())return;
                    boolean recording=!NotificationRules.OFF.equals(NotificationRules.options(this,p).mode);if(recording)on++;
                    if(recording||NotificationRules.adSelected(this,p))selected.add(p);
                }
                keys.sort(Comparator.<String>comparingInt(p->selected.contains(p)?0:1).thenComparing(installed::get,String.CASE_INSENSITIVE_ORDER));
                ArrayList<SourceRow> rows=new ArrayList<>();for(String p:keys){if(ticket!=generation||Thread.currentThread().isInterrupted())return;
                    rows.add(new SourceRow(p,installed.get(p),NotificationRules.options(this,p).mode,NotificationRules.adSelected(this,p)));}
                final int enabledCount=on;main.post(()->{if(ticket!=generation||isDestroyed())return;names.putAll(installed);sourceScreen.loaded(rows,enabledCount);});
            }catch(RuntimeException e){main.post(()->{if(ticket==generation&&!isDestroyed())sourceScreen.failed();});}
        });
    }
    private static String modeLabel(String m){return NotificationRules.FULL.equals(m)?"含正文":NotificationRules.COUNT.equals(m)?"仅计数":"不记录";}
    private void appSettings(){
        String pkg=editingPackage;String mode=NotificationRules.options(this,pkg).mode;boolean ad=NotificationRules.adSelected(this,pkg);
        add(content,NotificationAppSettingsCompose.create(this,pkg,name(pkg),mode,ad,NotificationRules.adsEnabled(this)),0);
    }
    private void saveApp(String pkg,String mode,boolean ad){try{NotificationRules.setApp(this,pkg,mode,ad);show();}catch(RuntimeException e){toast("设置未能保存");show();}}
    void notificationSourceFilter(String value){filter=value;}
    void notificationSourceAds(boolean enabled){try{NotificationRules.setAdsEnabled(this,enabled);}catch(RuntimeException e){toast("设置未能保存");show();}}
    void notificationOpenConfig(){startActivity(new Intent(this,ConfigActivity.class));}
    void notificationEditSource(String pkg){editingPackage=pkg;page=Page.APP;show();}
    void notificationSaveSource(String pkg,String mode,boolean ad){saveApp(pkg,mode,ad);}
    void notificationClearSource(String pkg,String label){
        GlassDialogs.show(GlassDialogs.builder(this).setTitle("清除该应用的记录？").setMessage("将删除 "+label+" 已保存的通知正文、更新记录和计数。")
            .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{
                io.submit(()->{try{NotificationStore.get(this).clearSource(pkg);main.post(()->{if(!isDestroyed())toast("来源记录已清除");});}
                    catch(RuntimeException e){main.post(()->{if(!isDestroyed())toast("清除失败");});}});
            }));
    }
}
