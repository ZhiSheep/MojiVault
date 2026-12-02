package app.moji.vault;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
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
    private enum Page { STATS, LOG, SETTINGS, SCOPE, APP }
    private Page page=Page.STATS, settingsOrigin=Page.STATS, scopeOrigin=Page.SETTINGS;
    private LocalDate day=LocalDate.now(),priorDay=day;
    private boolean priorWeek;
    private String priorSource="";
    private boolean week,drilled,resumedBefore,scopeDirect,animateChart;
    private int hour=-1,limit=40;
    private volatile int generation;
    private String source="",query="",filter="",editingPackage="";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Future<?> request;
    private LinearLayout content,results;
    private NoticeViews ui;
    private Dialog detail;
    private final Map<String,String> names=new LinkedHashMap<>();
    private List<String> filterPackages=new ArrayList<>();
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm"), TIME=DateTimeFormatter.ofPattern("HH:mm:ss"), DATE=DateTimeFormatter.ofPattern("M月d日"), STAMP=DateTimeFormatter.ofPattern("M月d日 HH:mm:ss");
    private final Runnable live=()->{if(!isFinishing()&&(page==Page.STATS||page==Page.LOG)&&day.equals(LocalDate.now())&&results!=null)load();};
    private final Runnable delayedSearch=this::load;
    private Runnable delayedScopeSearch;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);SecurityWindow.apply(this,getWindow());ui=new NoticeViews(this);
        if(b!=null){
            try{page=Page.valueOf(b.getString("page","STATS"));settingsOrigin=Page.valueOf(b.getString("settingsOrigin","STATS"));scopeOrigin=Page.valueOf(b.getString("scopeOrigin","SETTINGS"));day=LocalDate.parse(b.getString("day",day.toString()));}catch(IllegalArgumentException ignored){}
            scopeDirect=b.getBoolean("scopeDirect");
            week=b.getBoolean("week");drilled=b.getBoolean("drilled");hour=b.getInt("hour",-1);source=b.getString("source","");filter=b.getString("filter","");editingPackage=b.getString("app","");priorDay=LocalDate.parse(b.getString("priorDay",day.toString()));priorWeek=b.getBoolean("priorWeek");priorSource=b.getString("priorSource","");
        }else if("settings".equals(getIntent().getStringExtra("startAction"))){page=Page.SCOPE;scopeDirect=true;}
        show();
    }
    @Override protected void onResume(){
        super.onResume();SecurityWindow.apply(this,getWindow());NotificationStore.watch(live);
        if(page==Page.SCOPE||page==Page.APP||page==Page.SETTINGS){if(resumedBefore)show();}else load();resumedBefore=true;
    }
    @Override protected void onPause(){GlassCalendar.dismiss(this);GlassMenu.dismiss(this);NotificationStore.unwatch(live);main.removeCallbacks(delayedSearch);cancelScopeSearch();generation++;if(request!=null){request.cancel(true);request=null;}super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("page",page.name());b.putString("settingsOrigin",settingsOrigin.name());b.putString("scopeOrigin",scopeOrigin.name());b.putBoolean("scopeDirect",scopeDirect);b.putString("day",day.toString());
        b.putBoolean("week",week);b.putBoolean("drilled",drilled);b.putInt("hour",hour);b.putString("source",source);b.putString("filter",filter);b.putString("app",editingPackage);b.putString("priorDay",priorDay.toString());b.putBoolean("priorWeek",priorWeek);b.putString("priorSource",priorSource);
    }
    @Override protected void onDestroy(){main.removeCallbacks(delayedSearch);cancelScopeSearch();generation++;io.shutdownNow();if(detail!=null)detail.dismiss();super.onDestroy();}
    private void cancelScopeSearch(){if(delayedScopeSearch!=null)main.removeCallbacks(delayedScopeSearch);delayedScopeSearch=null;}
    @Override public void onBackPressed(){
        if(GlassCalendar.dismiss(this)||GlassMenu.dismiss(this))return;
        if(page==Page.APP){page=Page.SCOPE;show();return;}
        if(page==Page.SCOPE){if(scopeDirect)finish();else{page=scopeOrigin;show();}return;}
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
        generation++;if(request!=null)request.cancel(true);main.removeCallbacks(delayedSearch);cancelScopeSearch();results=null;
        if(page==Page.STATS)animateChart=true;
        if(page==Page.APP){content=Ui.screen(this,"来源设置",this::onBackPressed);appSettings();return;}
        if(page==Page.SCOPE){content=Ui.screen(this,"记录来源",this::onBackPressed);scope();return;}
        if(page==Page.SETTINGS){content=Ui.screen(this,"通知设置",this::onBackPressed);settingsBody();return;}
        content=mainScreen();
        add(content,ui.segmented(new String[]{"概览","记录"},page==Page.STATS?0:1,n->next(n==0?Page.STATS:Page.LOG)),3);
        if(page==Page.LOG){
            EditText search=Ui.field(this,"搜索通知标题或内容");search.setBackground(Ui.shape(this,Ui.raised(this),24));search.setText(query);search.setSingleLine(true);add(content,search,14);
            search.addTextChangedListener(watcher(s->{query=s;limit=40;main.removeCallbacks(delayedSearch);main.postDelayed(delayedSearch,220);}));
        }
        if(page==Page.LOG){TextView range=ui.small((week?span():date(day))+" · "+(source.isEmpty()?"全部应用":name(source))+"  ›");
            range.setMaxLines(1);range.setEllipsize(TextUtils.TruncateAt.END);ui.click(range,Color.TRANSPARENT,12,this::settings);Ui.pad(range,2,7,2,7);add(content,range,5);}
        if(page==Page.LOG&&hour>=0){LinearLayout cut=ui.row();cut.addView(ui.pill(range(hour)+"  ×",false,()->{hour=-1;show();}));add(content,cut,6);}
        results=ui.col();add(content,results,0);load();
    }
    private LinearLayout mainScreen(){
        LinearLayout frame=ui.col(),bar=ui.row();Ui.pad(bar,18,4,18,4);bar.setMinimumHeight(dp(60));
        TextView title=Ui.label(this,"通知助手",21,true);title.setAccessibilityHeading(true);ui.weight(bar,title);
        LinearLayout settings=HeaderChip.create(this,"settings","范围",false,"通知设置，选择时间和应用");settings.setOnClickListener(v->settings());
        bar.addView(settings,new LinearLayout.LayoutParams(-2,dp(48)));frame.addView(bar);
        LinearLayout body=Ui.contentScroll(this,frame);Ui.window(this,frame);return body;
    }
    private void settingsBody(){
        TextView title=Ui.label(this,"查看范围",25,true);title.setAccessibilityHeading(true);add(content,title,8);
        add(content,ui.small("选择要查看的时间和应用，返回后立即生效。"),7);
        LinearLayout period=Ui.card(this);ui.padded(period,16,15);add(content,period,18);
        TextView periodTitle=Ui.label(this,"时间范围",15,true);periodTitle.setAccessibilityHeading(true);add(period,periodTitle,0);
        add(period,ui.segmented(new String[]{"单日","近 7 日"},week?1:0,n->{boolean selected=n==1;if(week!=selected){week=selected;hour=-1;limit=40;show();}}),10);
        add(period,ui.entry(ui.badge("clock",40),week?"结束日期":"选择日期",week?"展示所选日期之前的 7 天":"查看所选日期的通知",date(day),this::pickDay),6);
        LinearLayout apps=Ui.card(this);ui.padded(apps,14,5);add(content,apps,12);
        add(apps,ui.entry(ui.badge("grid",40),"筛选应用",source.isEmpty()?"全部应用":name(source),null,this::pickSource),0);
        TextView recordTitle=Ui.label(this,"记录与权限",17,true);recordTitle.setAccessibilityHeading(true);add(content,recordTitle,22);
        LinearLayout controls=Ui.card(this);ui.padded(controls,14,4);add(content,controls,10);
        add(controls,ui.entry(ui.badge("bell",40),"记录来源与广告处理","选择要记录的应用和推广通知处理",null,()->next(Page.SCOPE)),0);
        add(content,Ui.button(this,"完成",true,this::onBackPressed),22);
    }
    private void pickDay(){
        GlassCalendar.show(this,null,day,LocalDate.of(1900,1,1),LocalDate.now(),value->{day=value;limit=40;show();});
    }
    private void pickSource(){
        List<String> choices=new ArrayList<>(filterPackages);
        for(String pkg:NotificationRules.packages(this))if(!choices.contains(pkg))choices.add(pkg);
        if(!source.isEmpty()&&!choices.contains(source))choices.add(source);
        choices.sort(Comparator.comparing(this::name,String.CASE_INSENSITIVE_ORDER));choices.add(0,"");
        String[] labels=new String[choices.size()];for(int i=0;i<choices.size();i++)labels[i]=i==0?"全部应用":name(choices.get(i));
        GlassDialogs.show(GlassDialogs.builder(this).setTitle("筛选应用").setSingleChoiceItems(labels,choices.indexOf(source),(d,w)->{
            d.dismiss();source=choices.get(w);limit=40;show();
        }).setNeutralButton("管理记录来源",(d,w)->next(Page.SCOPE)));
    }
    private static TextWatcher watcher(java.util.function.Consumer<String> cb){return new TextWatcher(){
        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        public void onTextChanged(CharSequence s,int start,int before,int count){cb.accept(s.toString());}
        public void afterTextChanged(Editable e){}
    };}
    private static String range(int h){return String.format(Locale.ROOT,"%02d:00–%02d:59",h,h+2);}
    private static class Report{
        int total,summaries,previous;
        final int[] bins;
        final Map<String,Integer> apps=new LinkedHashMap<>();
        List<String> packages;List<NotificationStore.Item> records;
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
                Set<String> packages=store.knownPackages();packages.addAll(NotificationRules.packages(this));r.packages=new ArrayList<>(packages);
                r.records=store.items(from,end,pkg,current==Page.LOG?term:"",current==Page.LOG?take+1:4);
                main.post(()->{if(ticket!=generation||isDestroyed()||isFinishing())return;filterPackages=r.packages;results.removeAllViews();if(current==Page.STATS)stats(r);else log(r,take);});
            }catch(RuntimeException ex){main.post(()->{if(ticket==generation&&!isDestroyed()){results.removeAllViews();add(results,Ui.muted(this,"本机通知记录暂时无法读取。"),18);}});}
        });
    }
    private void stats(Report r){
        boolean authorized=InboxListener.authorized(this);
        boolean configured=false;for(String p:NotificationRules.packages(this))if(!NotificationRules.OFF.equals(NotificationRules.options(this,p).mode)){configured=true;break;}
        LinearLayout hero=Ui.card(this);ui.padded(hero,18,18);
        LinearLayout top=ui.row(),heading=ui.col();heading.addView(Ui.label(this,"收到的通知",15,true));
        TextView scopeLabel=ui.small((week?span():date(day))+" · "+(source.isEmpty()?"全部应用":name(source)));
        scopeLabel.setMaxLines(1);scopeLabel.setEllipsize(TextUtils.TruncateAt.END);add(heading,scopeLabel,5);ui.weight(top,heading);
        add(hero,top,0);
        LinearLayout value=ui.row();value.setGravity(Gravity.BOTTOM);TextView number=Ui.label(this,Integer.toString(r.total),44,true);number.setIncludeFontPadding(false);value.addView(number);
        TextView unit=ui.small("条");Ui.pad(unit,7,0,0,7);value.addView(unit);add(hero,value,14);
        int delta=r.total-r.previous;String change=r.total==0&&r.previous==0?"":delta==0?"与前日相同":("较前日"+(delta>0?"多 ":"少 ")+Math.abs(delta)+" 条");
        LinearLayout context=ui.row();ui.weight(context,ui.small(r.apps.size()+" 个应用来源"));
        String comparison=week?(r.total>0?"日均 "+String.format(Locale.CHINA,"%.1f",r.total/7.0)+" 条":""):change;
        if(!comparison.isEmpty())context.addView(ui.small(comparison));add(hero,context,3);
        if(r.total>0){
            View divider=new View(this);divider.setBackgroundColor(Ui.line(this));LinearLayout.LayoutParams rule=new LinearLayout.LayoutParams(-1,dp(1));rule.topMargin=dp(18);hero.addView(divider,rule);
            LinearLayout chartHead=ui.row();ui.weight(chartHead,Ui.label(this,week?"每日分布":"时段分布",15,true));chartHead.addView(ui.small("点击查看记录"));add(hero,chartHead,17);
            chart(hero,r.bins,animateChart);animateChart=false;
        }
        add(results,hero,12);
        if(!authorized||!configured){
            LinearLayout setup=Ui.card(this);View icon=ui.badge("settings",40);
            add(setup,ui.entry(icon,!authorized?"开启通知访问":"选择记录来源",!authorized?"在系统设置中授权后，选择要记录的应用。":"可按应用选择保留正文或仅计数量。",null,!authorized?this::access:()->next(Page.SCOPE)),0);
            if(!authorized)add(setup,ui.link("先选择应用",()->next(Page.SCOPE)),0);add(results,setup,10);
        }
        if(r.total==0&&r.records.isEmpty()){statusFooters(r);return;}
        LinearLayout sources=Ui.card(this);ui.padded(sources,18,16);add(results,sources,12);
        LinearLayout head=ui.row();TextView appHeading=Ui.label(this,"应用来源",17,true);appHeading.setAccessibilityHeading(true);ui.weight(head,appHeading);head.addView(ui.small(r.apps.size()+" 个"));add(sources,head,0);
        if(r.apps.isEmpty()){TextView empty=ui.small("所选时间内还没有通知记录。");Ui.pad(empty,0,7,0,2);add(sources,empty,4);}
        else{
            List<Map.Entry<String,Integer>> sorted=new ArrayList<>(r.apps.entrySet());
            sorted.sort((a,b)->{int n=Integer.compare(b.getValue(),a.getValue());return n!=0?n:name(a.getKey()).compareToIgnoreCase(name(b.getKey()));});
            for(int i=0;i<sorted.size();i++){
                Map.Entry<String,Integer> e=sorted.get(i);String pkg=e.getKey();int count=e.getValue();
                LinearLayout line=ui.row();ui.padded(line,0,7);line.addView(ui.appIcon(pkg,36),new LinearLayout.LayoutParams(dp(36),dp(36)));ui.gap(line,11);
                LinearLayout mid=ui.col();TextView appName=Ui.label(this,name(pkg),14,true);ui.oneLine(appName);mid.addView(appName);
                LinearLayout bar=ui.row();bar.setBackground(Ui.shape(this,Ui.raised(this),4));bar.setClipToOutline(true);
                View fill=new View(this);fill.setBackground(Ui.shape(this,Ui.fg(this),4));bar.addView(fill,new LinearLayout.LayoutParams(0,dp(4),Math.max(1,count)));
                int rest=Math.max(0,r.total-count);if(rest>0)bar.addView(new View(this),new LinearLayout.LayoutParams(0,dp(4),rest));
                LinearLayout.LayoutParams track=new LinearLayout.LayoutParams(-1,dp(4));track.topMargin=dp(7);mid.addView(bar,track);ui.weight(line,mid);ui.gap(line,13);
                LinearLayout counts=ui.col();counts.setGravity(Gravity.RIGHT);TextView amount=Ui.label(this,count+" 条",14,true);amount.setGravity(Gravity.RIGHT);counts.addView(amount);
                TextView fraction=ui.small(r.total==0?"0%":Math.round(count*100f/r.total)+"%");fraction.setGravity(Gravity.RIGHT);add(counts,fraction,3);line.addView(counts);
                line.setContentDescription(name(pkg)+"，"+count+" 条通知，查看记录");ui.click(line,Color.TRANSPARENT,12,()->drill(pkg,null,null));add(sources,line,i==0?8:1);
                if(i<sorted.size()-1)ui.line(sources);
            }
        }
        LinearLayout recent=Ui.card(this);add(results,recent,12);LinearLayout recentHead=ui.row();TextView recentTitle=Ui.label(this,"最近通知",17,true);recentTitle.setAccessibilityHeading(true);ui.weight(recentHead,recentTitle);recentHead.addView(ui.link("全部记录 ›",()->drill(source,null,null)));add(recent,recentHead,0);
        if(r.records.isEmpty())add(recent,ui.small(r.total==0?"有新记录时会显示在这里。":"所选范围没有保留正文的通知。"),3);
        for(NotificationStore.Item i:r.records)recordRow(recent,i);
        statusFooters(r);
    }
    private void statusFooters(Report r){
        if(r.summaries>0)add(results,ui.small("已排除 "+r.summaries+" 条分组摘要。"),12);
        if(getSharedPreferences("notification-health",0).getLong("errorTime",0)>System.currentTimeMillis()-86_400_000L)add(results,ui.small("过去一天有通知未能完整读取或保存。"),8);
    }
    private void chart(LinearLayout hero,int[] data,boolean animate){
        int max=1;for(int n:data)max=Math.max(n,max);
        FrameLayout grid=new FrameLayout(this);
        for(int h:new int[]{22,48,74}){View rule=new View(this);rule.setBackgroundColor(Ui.line(this));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(h);grid.addView(rule,lp);}
        LinearLayout plot=ui.row();plot.setGravity(Gravity.BOTTOM);
        grid.addView(plot,new FrameLayout.LayoutParams(-1,dp(100)));add(hero,grid,11);
        for(int i=0;i<data.length;i++){
            final int idx=i,n=data[i];LinearLayout col=ui.col();col.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            TextView amount=ui.small(n==0?"":String.valueOf(n));amount.setTextSize(10);amount.setGravity(Gravity.CENTER);col.addView(amount,new LinearLayout.LayoutParams(-1,dp(16)));
            View bar=new View(this);int shade=(Ui.mutedColor(this)&0xffffff)|0xa8000000;
            bar.setBackground(Ui.shape(this,n==0?Ui.raised(this):n==max?Ui.fg(this):shade,5));
            col.addView(bar,new LinearLayout.LayoutParams(dp(15),dp(n==0?3:Math.max(5,64*n/max))));
            String label=week?String.valueOf(day.minusDays(6-i).getDayOfMonth()):String.format(Locale.ROOT,"%02d",i*3);
            TextView t=ui.small(label);t.setTextSize(10);t.setGravity(Gravity.CENTER);LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,dp(16));labelParams.topMargin=dp(4);col.addView(t,labelParams);
            col.setContentDescription((week?DATE.format(day.minusDays(6-i)):range(i*3))+"，"+n+" 条通知，查看记录");
            ui.click(col,Color.TRANSPARENT,8,()->{if(week)drill(source,null,day.minusDays(6-idx));else drill(source,idx*3,null);});
            plot.addView(col,new LinearLayout.LayoutParams(0,dp(100),1));
            if(n>0&&animate&&Motion.enabled()){
                bar.setPivotY(dp(Math.max(5,64*n/max)));bar.setScaleY(.35f);bar.setAlpha(.5f);
                bar.animate().scaleY(1f).alpha(1f).setStartDelay(i*15L).setDuration(230).setInterpolator(Motion.EASE_OUT).start();
            }
        }
    }
    private void recordRow(LinearLayout group,NotificationStore.Item item){
        LinearLayout row=ui.row();row.addView(ui.appIcon(item.pkg,36),new LinearLayout.LayoutParams(dp(36),dp(36)));ui.gap(row,10);
        LinearLayout texts=ui.col();TextView title=Ui.label(this,item.last.title.isEmpty()?name(item.pkg):item.last.title,15,true);ui.oneLine(title);texts.addView(title);
        TextView sub=ui.small(item.last.body.isEmpty()?name(item.pkg):item.last.body);ui.oneLine(sub);add(texts,sub,3);ui.weight(row,texts);ui.gap(row,6);
        LinearLayout right=ui.col();right.setGravity(Gravity.RIGHT);TextView stamp=ui.small(when(item.at,CLOCK));stamp.setGravity(Gravity.RIGHT);right.addView(stamp);
        right.addView(new ToolIcon(this,"forward",Ui.mutedColor(this),13),new LinearLayout.LayoutParams(dp(16),dp(20)));row.addView(right,new LinearLayout.LayoutParams(dp(48),-2));
        ui.click(row,Color.TRANSPARENT,12,()->loadDetail(item));ui.padded(row,2,9);row.setMinimumHeight(dp(60));add(group,row,0);ui.line(group);
    }
    private void log(Report r,int take){
        int count=hour>=0?r.bins[hour/3]:r.total;
        LinearLayout group=Ui.card(this);add(results,group,12);LinearLayout head=ui.row();ui.weight(head,Ui.label(this,"通知记录",19,true));head.addView(ui.small(count+" 条新增"));add(group,head,0);
        if(r.records.isEmpty()){
            LinearLayout empty=ui.col();add(group,empty,8);
            ui.info(empty,query.isEmpty()?"没有可查看的正文":"没有匹配的通知",query.isEmpty()?"正文保留 7 天。仅计数来源可以在统计中查看。":"可以更换日期、应用或搜索词。");
            LinearLayout actions=ui.row();actions.addView(ui.link("清除筛选",()->{source="";query="";day=LocalDate.now();week=true;hour=-1;show();}));
            actions.addView(ui.link("设置记录范围",()->next(Page.SCOPE)));add(empty,actions,4);return;
        }
        String last="";String[] bands={"凌晨","上午","下午","晚间"};
        for(int i=0;i<Math.min(take,r.records.size());i++){
            NotificationStore.Item item=r.records.get(i);ZonedDateTime time=Instant.ofEpochMilli(item.at).atZone(ZoneId.systemDefault());int seg=time.getHour()/6;
            String period=DATE.format(time)+" · "+bands[seg];if(!period.equals(last)){
                LinearLayout h=ui.row();ui.weight(h,Ui.label(this,period,14,true));h.addView(ui.small(String.format(Locale.ROOT,"%02d:00–%02d:59",seg*6,seg*6+5)));add(group,h,15);last=period;
            }
            recordRow(group,item);
        }
        if(r.records.size()>take)add(group,ui.link("显示更多",()->{limit+=40;load();}),6);
    }
    private void loadDetail(NotificationStore.Item item){
        Page origin=page;
        io.submit(()->{NotificationStore.HistoryPage slice=NotificationStore.get(this).history(item,0,0);
            main.post(()->{if(isDestroyed()||isFinishing()||page!=origin)return;if(slice.lines.isEmpty()){toast("此记录的正文已清理");return;}showDetail(item,slice);});
        });
    }
    private View roundControl(String glyph,String description,Runnable action){
        ToolIcon control=new ToolIcon(this,glyph,Ui.fg(this),20);
        control.setContentDescription(description);
        control.setBackground(Glass.control(this,Ui.raised(this),24));
        control.setOnClickListener(v->action.run());
        control.setFocusable(true);
        return control;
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
        Dialog sheet=new Dialog(this);detail=sheet;sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=ui.col();Ui.pad(panel,18,4,18,12);
        panel.setBackground(Glass.surface(this,Ui.surface(this),29));
        panel.setClipToOutline(true);
        panel.setOnApplyWindowInsetsListener((v,in)->{
            Insets safe=in.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(18)+safe.left,dp(4),dp(18)+safe.right,dp(12)+safe.bottom);
            return in;
        });
        FrameLayout grip=new FrameLayout(this);grip.setContentDescription("展开或收起通知详情");
        View line=new View(this);line.setBackground(Ui.shape(this,Ui.mix(Ui.surface(this),Ui.fg(this),.48f),3));
        grip.addView(line,new FrameLayout.LayoutParams(dp(35),dp(4),Gravity.CENTER));
        panel.addView(grip,new LinearLayout.LayoutParams(-1,dp(24)));
        boolean[] expanded={false};
        grip.setOnClickListener(v->{Window window=sheet.getWindow();if(window!=null){expanded[0]=!expanded[0];sheetSize(window,expanded[0]);}});
        grip.setOnTouchListener(new View.OnTouchListener(){
            float start;
            public boolean onTouch(View view,android.view.MotionEvent event){
                float delta=event.getRawY()-start;
                switch(event.getActionMasked()){
                    case android.view.MotionEvent.ACTION_DOWN:start=event.getRawY();return true;
                    case android.view.MotionEvent.ACTION_MOVE:panel.setTranslationY(Math.max(0,delta));return true;
                    case android.view.MotionEvent.ACTION_UP:
                        panel.setTranslationY(0);
                        if(delta>dp(70)){sheet.dismiss();return true;}
                        if(delta < -dp(36)){Window w=sheet.getWindow();if(w!=null){expanded[0]=true;sheetSize(w,true);}}
                        else if(Math.abs(delta)<ViewConfiguration.get(NotificationsActivity.this).getScaledTouchSlop())view.performClick();
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:panel.setTranslationY(0);return true;
                    default:return false;
                }
            }
        });
        LinearLayout h=ui.row();h.addView(roundControl("close","关闭通知详情",sheet::dismiss),new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView heading=Ui.label(this,"通知详情",19,true);heading.setGravity(Gravity.CENTER);ui.weight(h,heading);
        View more=roundControl("ellipsis","更多通知操作",()->{});h.addView(more,new LinearLayout.LayoutParams(dp(44),dp(44)));
        more.setOnClickListener(v->new GlassMenu(this,more,null)
            .item("inbox","查看该应用记录",()->{sheet.dismiss();drill(item.pkg,null,null);})
            .item("settings","通知设置",()->{sheet.dismiss();settings();}).show());add(panel,h,0);
        NotificationStore.Version latest=initial.lines.get(initial.lines.size()-1);
        LinearLayout who=ui.row();who.addView(ui.appIcon(item.pkg,50),new LinearLayout.LayoutParams(dp(50),dp(50)));ui.gap(who,12);
        LinearLayout identity=ui.col();TextView title=Ui.label(this,latest.title.isEmpty()?"通知":latest.title,21,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);identity.addView(title);add(identity,ui.small(name(item.pkg)+" · "+when(item.at,CLOCK)),1);ui.weight(who,identity);add(panel,who,12);
        LinearLayout tabHost=ui.col();add(panel,tabHost,13);
        ScrollView scroll=new ScrollView(this);LinearLayout body=ui.col();scroll.addView(body);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        class Tabs{
            NotificationStore.HistoryPage slice=initial;boolean loading;
            void move(int offset){
                if(loading)return;loading=true;io.submit(()->{NotificationStore.HistoryPage page=NotificationStore.get(NotificationsActivity.this).history(item,offset,initial.newestId);
                    main.post(()->{loading=false;if(sheet.isShowing()&&!isDestroyed()){slice=page;draw(1);}});});
            }
            void draw(int i){
                tabHost.removeAllViews();add(tabHost,ui.segmented(new String[]{"内容","时间线"},i,this::draw),0);body.removeAllViews();scroll.scrollTo(0,0);
                if(i==0){
                    LinearLayout copy=ui.col();Ui.pad(copy,14,12,14,14);copy.setBackground(Ui.shape(NotificationsActivity.this,Ui.raised(NotificationsActivity.this),18));
                    add(copy,ui.small("通知正文"),0);TextView text=Ui.label(NotificationsActivity.this,latest.body.isEmpty()?"应用没有提供正文。":latest.body,16,false);
                    text.setLineSpacing(dp(3),1);text.setTextIsSelectable(true);add(copy,text,6);add(body,copy,12);
                    fact(body,"首次收到",when(item.at,STAMP));if(latest.at!=item.at)fact(body,"最后更新",when(latest.at,STAMP));
                    if(item.removed!=0)fact(body,"离开通知栏",when(item.removed,STAMP));
                    if(item.ad>0)fact(body,"推广筛选",item.ad==2?"已从通知栏移除":"已请求系统移除");
                }else{
                    if(slice.hasOlder)add(body,ui.link("查看更早的更新",()->move(slice.offset+40)),4);
                    String lastDate="";for(int j=0;j<slice.lines.size();j++){
                        NotificationStore.Version v=slice.lines.get(j);String stamp=when(v.at,DATE);if(!stamp.equals(lastDate)){add(body,ui.small(stamp+" · 本地时间"),13);lastDate=stamp;}
                        String label=j==0&&!slice.hasOlder?"首次收到":"内容更新";String message=v.title.isEmpty()?v.body:v.body.isEmpty()?v.title:v.title+"\n"+v.body;
                        timelineRow(body,label,when(v.at,TIME),message,false);
                    }
                    if(slice.offset>0)add(body,ui.link("查看较新的更新",()->move(Math.max(0,slice.offset-40))),4);
                    if(slice.offset==0&&item.removed>0){String stamp=when(item.removed,DATE);if(!stamp.equals(lastDate))add(body,ui.small(stamp+" · 本地时间"),10);timelineRow(body,"通知已移除",when(item.removed,TIME),"",true);}
                }
            }
        }new Tabs().draw(0);
        sheet.setContentView(panel);Window w=sheet.getWindow();if(w==null)return;
        SecurityWindow.apply(this,w);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setBackgroundDrawable(Ui.shape(this,Color.TRANSPARENT,29));
        w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        w.setDimAmount(.44f);
        w.setDecorFitsSystemWindows(false);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        if(Build.VERSION.SDK_INT>=31&&getWindowManager().isCrossWindowBlurEnabled())w.setBackgroundBlurRadius(dp(16));
        sheetSize(w,false);sheet.show();
        WindowInsetsController bars=w.getDecorView().getWindowInsetsController();
        int light=WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(bars!=null)bars.setSystemBarsAppearance(Color.luminance(Ui.surface(this))>.5f?light:0,light);
        panel.requestApplyInsets();
    }
    private void fact(LinearLayout parent,String label,String value){
        LinearLayout line=ui.row();ui.weight(line,ui.small(label));line.addView(Ui.label(this,value,14,false));ui.padded(line,2,9);add(parent,line,2);ui.line(parent);
    }
    private void timelineRow(LinearLayout parent,String label,String time,String message,boolean end){
        LinearLayout row=ui.row();row.setGravity(Gravity.TOP);LinearLayout rail=ui.col();rail.setGravity(Gravity.CENTER_HORIZONTAL);Ui.pad(rail,0,7,0,0);
        View dot=new View(this);dot.setBackground(Ui.shape(this,end?Ui.mutedColor(this):Ui.accent(this),5));rail.addView(dot,new LinearLayout.LayoutParams(dp(8),dp(8)));
        if(!end){View stem=new View(this);stem.setBackgroundColor((Ui.mutedColor(this)&0xffffff)|0x45000000);rail.addView(stem,new LinearLayout.LayoutParams(dp(1),-1));}
        row.addView(rail,new LinearLayout.LayoutParams(dp(16),-1));ui.gap(row,7);
        LinearLayout text=ui.col(),heading=ui.row();ui.weight(heading,Ui.label(this,label,15,true));heading.addView(ui.small(time));add(text,heading,0);
        if(!message.isEmpty()){TextView m=Ui.muted(this,message);m.setTextIsSelectable(true);add(text,m,4);}Ui.pad(text,0,0,0,13);ui.weight(row,text);add(parent,row,3);
    }
    private void access(){
        Intent intent=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,new ComponentName(this,InboxListener.class).flattenToString());
        try{startActivity(intent);}catch(android.content.ActivityNotFoundException ex){
            try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
            catch(android.content.ActivityNotFoundException noSettings){toast("请在系统设置中搜索“通知使用权”");}
        }
    }
    private void scope(){
        boolean has=InboxListener.authorized(this);LinearLayout auth=Ui.card(this);Ui.pad(auth,12,3,12,3);
        add(auth,ui.entry(ui.badge("shield-check",40),"通知访问",has?"Android 已授权":"在 Android 中授权墨记读取通知",has?"管理":"前往授权",this::access),0);add(content,auth,12);
        LinearLayout controls=Ui.card(this);Ui.pad(controls,14,4,14,4);add(content,controls,10);
        LinearLayout adLine=ui.row();View badge=ui.badge("inbox",36);adLine.addView(badge,new LinearLayout.LayoutParams(dp(36),dp(36)));ui.gap(adLine,12);
        LinearLayout adTitle=ui.col();adTitle.addView(Ui.label(this,"广告推送消除",16,true));add(adTitle,ui.small("仅移除所选来源明确标记的推广"),2);ui.weight(adLine,adTitle);
        Switch master=new Switch(this);master.setContentDescription("广告推送消除");master.setChecked(NotificationRules.adsEnabled(this));master.setMinHeight(dp(48));
        master.setOnCheckedChangeListener((v,on)->{try{NotificationRules.setAdsEnabled(this,on);}catch(RuntimeException e){toast("设置未能保存");show();}});adLine.addView(master);add(controls,adLine,0);ui.line(controls);
        add(controls,ui.entry(ui.badge("config",40),"AI 与配置导入","绑定规则文件，或导入和导出 JSON",null,()->startActivity(new Intent(this,ConfigActivity.class))),0);
        LinearLayout summary=ui.row();ui.weight(summary,Ui.label(this,"应用来源",20,true));TextView counter=ui.small("");summary.addView(counter);add(content,summary,19);
        EditText search=Ui.field(this,"搜索应用名称或包名");search.setBackground(Ui.shape(this,Ui.raised(this),25));search.setText(filter);add(content,search,9);LinearLayout list=ui.col();add(content,list,8);
        int ticket=generation;
        io.submit(()->{
            if(ticket!=generation)return;
            try{
                Map<String,String> installed=new LinkedHashMap<>();Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo info:getPackageManager().queryIntentActivities(launcher,0)){
                    if(ticket!=generation||Thread.currentThread().isInterrupted())return;
                    if(info.activityInfo!=null&&!getPackageName().equals(info.activityInfo.packageName))installed.put(info.activityInfo.packageName,info.loadLabel(getPackageManager()).toString());
                }
                Set<String> old=NotificationStore.get(this).knownPackages();old.addAll(NotificationRules.packages(this));
                for(String p:old){if(ticket!=generation||Thread.currentThread().isInterrupted())return;if(!installed.containsKey(p)){try{installed.put(p,getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p,0)).toString());}
                    catch(android.content.pm.PackageManager.NameNotFoundException e){installed.put(p,p);}}
                }
                List<String> keys=new ArrayList<>(installed.keySet());Set<String> enabled=new HashSet<>();int on=0;
                for(String p:keys){if(ticket!=generation||Thread.currentThread().isInterrupted())return;
                    boolean record=!NotificationRules.OFF.equals(NotificationRules.options(this,p).mode);if(record)on++;
                    if(record||NotificationRules.adSelected(this,p))enabled.add(p);
                }
                keys.sort(Comparator.<String>comparingInt(p->enabled.contains(p)?0:1).thenComparing(installed::get,String.CASE_INSENSITIVE_ORDER));final int enabledCount=on;
                main.post(()->{if(ticket!=generation||isDestroyed())return;names.putAll(installed);
                    counter.setText(enabledCount+" / "+keys.size()+" 个已开启");filter=search.getText().toString();paintSources(list,keys);
                    search.addTextChangedListener(watcher(s->{filter=s;cancelScopeSearch();delayedScopeSearch=()->{delayedScopeSearch=null;if(ticket==generation&&!isDestroyed())paintSources(list,keys);};main.postDelayed(delayedScopeSearch,120);}));});
            }catch(RuntimeException e){main.post(()->{if(ticket==generation&&!isDestroyed())add(list,ui.small("来源列表暂时无法读取，可使用规则文件导入。"),5);});}
        });
    }
    private void paintSources(LinearLayout list,List<String> keys){
        list.removeAllViews();String q=filter.trim().toLowerCase(Locale.ROOT);List<String> matches=new ArrayList<>();
        for(String p:keys)if(p.toLowerCase(Locale.ROOT).contains(q)||name(p).toLowerCase(Locale.ROOT).contains(q))matches.add(p);
        String entered=filter.trim();if(NotificationRules.isPackage(entered)&&!matches.contains(entered)&&!entered.equals(getPackageName()))matches.add(entered);
        if(matches.isEmpty()){add(list,ui.small("未找到来源。可以输入完整安卓包名添加。"),6);return;}
        LinearLayout group=Ui.card(this);Ui.pad(group,12,3,12,3);add(list,group,0);
        int max=Math.min(matches.size(),50);for(int i=0;i<max;i++){
            String p=matches.get(i),label=name(p),mode=NotificationRules.options(this,p).mode;boolean ad=NotificationRules.adSelected(this,p);
            if(i>0)ui.line(group);
            String hint=ad?"已选入推广筛选":p.equals(label)?"使用包名配置":p;
            add(group,ui.entry(ui.appIcon(p,40),label,hint,modeLabel(mode),()->{editingPackage=p;page=Page.APP;show();}),0);
        }
        if(matches.size()>max)add(list,ui.small("还有 "+(matches.size()-max)+" 个来源，输入应用名称可定位。"),8);
    }
    private static String modeLabel(String m){return NotificationRules.FULL.equals(m)?"含正文":NotificationRules.COUNT.equals(m)?"仅计数":"不记录";}
    private void appSettings(){
        String pkg=editingPackage;String mode=NotificationRules.options(this,pkg).mode;boolean ad=NotificationRules.adSelected(this,pkg);
        LinearLayout identity=ui.row();identity.addView(ui.appIcon(pkg,54),new LinearLayout.LayoutParams(dp(54),dp(54)));ui.gap(identity,14);LinearLayout meta=ui.col();meta.addView(Ui.label(this,name(pkg),24,true));add(meta,ui.small(pkg),3);ui.weight(identity,meta);add(content,identity,5);
        ui.section(content,"记录方式",null,null);LinearLayout choices=Ui.card(this);Ui.pad(choices,12,4,12,4);add(content,choices,1);
        String[] values={NotificationRules.FULL,NotificationRules.COUNT,NotificationRules.OFF};
        String[] titles={"记录内容与数量","仅记录数量","不记录"};String[] hints={"保留标题和正文，可搜索和查看更新。","统计来源与收取时段。","停止记录这个应用的新通知。"};
        for(int i=0;i<values.length;i++){
            int idx=i;if(i>0)ui.line(choices);LinearLayout row=ui.row();LinearLayout text=ui.col();text.addView(Ui.label(this,titles[i],16,true));add(text,ui.small(hints[i]),3);ui.weight(row,text);
            boolean selected=values[i].equals(mode);
            TextView mark=Ui.label(this,selected?"●":"○",22,true);mark.setTextColor(selected?Ui.accent(this):Ui.mutedColor(this));row.addView(mark);row.setSelected(selected);row.setContentDescription(titles[i]+"，"+(selected?"已选":"未选"));
            ui.click(row,Color.TRANSPARENT,13,()->{if(!selected)saveApp(pkg,values[idx],ad);});ui.padded(row,3,10);add(choices,row,0);
        }
        ui.section(content,"推广筛选",null,null);LinearLayout opt=Ui.card(this);add(content,opt,0);
        Switch allow=new Switch(this);allow.setTextColor(Ui.fg(this));allow.setText("移除该应用的明确推广");allow.setChecked(ad);allow.setMinimumHeight(dp(46));allow.setOnCheckedChangeListener((v,checked)->saveApp(pkg,mode,checked));add(opt,allow,0);
        add(opt,ui.small(NotificationRules.adsEnabled(this)?"会话、支付、安全提醒和高优先级通知会保留。":"需在记录范围中开启「广告推送消除」后才会移除。"),3);
        add(content,ui.small("这些设置会用于之后收到的通知。既有记录可以单独清除。"),15);
        LinearLayout actions=ui.row();actions.addView(ui.link("清除该来源的历史",()->{
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("清除该应用的记录？").setMessage("将删除 "+name(pkg)+" 已保存的通知正文、更新记录和计数。")
                .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{
                    io.submit(()->{try{NotificationStore.get(this).clearSource(pkg);main.post(()->{if(!isDestroyed())toast("来源记录已清除");});}
                        catch(RuntimeException e){main.post(()->{if(!isDestroyed())toast("清除失败");});}});
                }));
        }));add(content,actions,4);
    }
    private void saveApp(String pkg,String mode,boolean ad){try{NotificationRules.setApp(this,pkg,mode,ad);show();}catch(RuntimeException e){toast("设置未能保存");show();}}
}
