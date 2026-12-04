package app.moji.vault;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.activity.ComponentDialog;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local countdowns with optional times and a separate, derived history. */
public final class TimeActivity extends MojiActivity {
    private static final int LIST=0, DETAIL=1, EDIT=2;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService photoIO=Executors.newFixedThreadPool(2);
    private static final ExecutorService SAVE_IO=Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.ConcurrentHashMap<String,PendingSave> SAVES=new java.util.concurrent.ConcurrentHashMap<>();
    private static final class PendingSave {volatile boolean done;volatile long id;volatile String error="保存失败";}
    private final Handler clock=new Handler(Looper.getMainLooper());
    private TimeComposeList composeList;
    private boolean resumed,visibleSyncQueued,stateSaved,openPending;
    private Runnable savePoll;
    private final Runnable tick=this::updateClock;
    private final Runnable syncVisible=this::refreshVisible;
    private void refreshVisible(){
        visibleSyncQueued=false;if(!resumed||page!=LIST)return;
        if(composeList!=null)composeList.update(Instant.now());
    }
    private void updateClock(){
        Instant now=Instant.now();boolean reload=false;
        if(page==LIST){
            if(nextTransition!=null&&!now.isBefore(nextTransition)){nextTransition=null;reload=true;}
            if(composeList!=null)composeList.update(now);
            if(reload)loadList();
        }else if(page==DETAIL&&composeDetail!=null&&detailOccurrence!=null){
            DateRecords.Row current=detailOccurrence.row;
            if(current.kind!=DateRecords.ANNIVERSARY&&!detailIsPast&&DateMath.completed(detailOccurrence.date,current.timeMinute,now,ZoneId.systemDefault())){
                DateRecords.Row row=detailOccurrence.row;LocalDate due=DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,ZoneId.systemDefault());
                detailOccurrence=new Occurrence(row,due);detailIsPast=DateMath.completed(due,row.timeMinute,now,ZoneId.systemDefault());
            }
            composeDetail.update(distance(detailOccurrence,now,detailIsPast),format(detailOccurrence.date,current.timeMinute),
                    current.kind!=DateRecords.ANNIVERSARY&&current.displayMode!=DateRecords.DISPLAY_SIMPLE&&current.createdAt==0&&!detailIsPast);
        }
        scheduleClock();
    }
    private int page=LIST,historyLimit=40;
    private volatile int generation;
    private int openSerial;
    private boolean history,busy,animateList=true,randomLoading;
    private volatile int photoSerial;
    private long editingId;
    private String editingRevision="",creationToken="";
    private LocalDate editingDate,originalDate;
    private int editingCycle,originalCycle,originalTime,editingKind,originalKind,editingDisplay,originalDisplay;
    private String originalName="",originalNote="";
    private String editingIcon="clock",originalIcon="clock",editingImage="",originalImage="";
    private TimeEditorCompose composeEditor;
    private TimeDetailCompose composeDetail;
    private Instant nextTransition;
    private LinearLayout body;
    private FrameLayout screenRoot;private View scrollLayer,floatingAdd;
    private DateRecords.Row detail;
    private Occurrence detailOccurrence;
    private Dialog detailSheet;
    private TimeSheetMotion sheetMotion;
    private TimeSheetMotion.Origin detailOrigin;
    private boolean detailIsPast;

    private static final class Occurrence {
        final DateRecords.Row row;final LocalDate date;
        Occurrence(DateRecords.Row row,LocalDate date){this.row=row;this.date=date;}
        Instant order(ZoneId zone){return DateMath.boundary(date,row.timeMinute,zone);}
    }
    private static final class ListData {
        final List<Occurrence> upcoming=new ArrayList<>(),past=new ArrayList<>();
        boolean more;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state!=null)history=state.getBoolean("history");
        if(state!=null&&state.getInt("page")==EDIT){
            LocalDate day=parseDate(state.getString("date"),LocalDate.now().plusDays(30));
            creationToken=state.getString("creationToken","");
            showEdit(state.getLong("id"),state.getString("revision",""),day,state.getInt("time",-1),state.getInt("cycle"),state.getString("name",""),state.getString("note",""),state.getString("icon","clock"),state.getString("image",""),state.getInt("kind",DateRecords.COUNTDOWN),state.getInt("display",DateRecords.DISPLAY_SIMPLE));
            if(composeEditor!=null)composeEditor.restoreTime(state.getBoolean("exact",false),state.getString("hour","09"),state.getString("minute","00"));
            originalName=state.getString("originalName",originalName);originalNote=state.getString("originalNote",originalNote);
            originalIcon=state.getString("originalIcon",originalIcon);originalImage=state.getString("originalImage",originalImage);
            originalDate=parseDate(state.getString("originalDate"),originalDate);originalTime=state.getInt("originalTime",originalTime);originalCycle=state.getInt("originalCycle",originalCycle);
            originalKind=state.getInt("originalKind",originalKind);
            originalDisplay=state.getInt("originalDisplay",originalDisplay);
        }else if(state!=null&&state.getInt("page")==DETAIL&&state.getLong("id")!=0){
            String occurrence=state.getString("occurrence");loadDetail(state.getLong("id"),occurrence==null?null:parseDate(occurrence,null));
        }else if("add".equals(getIntent().getStringExtra("startAction")))add();else showList();
    }
    private static LocalDate parseDate(String value,LocalDate fallback){try{return LocalDate.parse(value);}catch(Exception ignored){return fallback;}}
    @Override protected void onSaveInstanceState(Bundle out){
        stateSaved=true;super.onSaveInstanceState(out);out.putInt("page",page);out.putBoolean("history",history);
        if(page==EDIT&&composeEditor!=null){
            out.putLong("id",editingId);out.putString("revision",editingRevision);out.putString("date",editingDate.toString());
            out.putString("creationToken",creationToken);
            out.putInt("time",readTime());out.putBoolean("exact",composeEditor.getExact());out.putString("hour",composeEditor.getHour());out.putString("minute",composeEditor.getMinuteText());
            out.putInt("cycle",editingCycle);out.putString("name",composeEditor.getName());out.putString("note",composeEditor.getNote());
            out.putInt("kind",editingKind);out.putInt("originalKind",originalKind);
            out.putInt("display",editingDisplay);out.putInt("originalDisplay",originalDisplay);
            out.putString("icon",editingIcon);out.putString("image",editingImage);out.putString("originalIcon",originalIcon);out.putString("originalImage",originalImage);
            out.putString("originalName",originalName);out.putString("originalNote",originalNote);out.putString("originalDate",originalDate.toString());out.putInt("originalTime",originalTime);out.putInt("originalCycle",originalCycle);
        }else if(page==DETAIL&&detail!=null){out.putLong("id",detail.id);if(detailIsPast&&detailOccurrence!=null)out.putString("occurrence",detailOccurrence.date.toString());}
    }
    @Override protected void onResume(){super.onResume();resumed=true;stateSaved=false;if(savePoll!=null){clock.removeCallbacks(savePoll);clock.post(savePoll);}if(page==EDIT&&composeEditor!=null&&!busy)paintVisuals();if(page==LIST&&body!=null)loadList();else if(page==DETAIL&&detail!=null){
        if(detailSheet!=null&&detailSheet.isShowing())updateClock();else loadDetail(detail.id,detailIsPast&&detailOccurrence!=null?detailOccurrence.date:null);}scheduleClock();}
    @Override protected void onPause(){resumed=false;openSerial++;if(openPending){openPending=false;generation++;}GlassCalendar.dismiss(this);GlassMenu.dismiss(this);clock.removeCallbacks(tick);if(savePoll!=null)clock.removeCallbacks(savePoll);if(scrollLayer!=null)scrollLayer.removeCallbacks(syncVisible);visibleSyncQueued=false;super.onPause();}
    @Override protected void onDestroy(){generation++;photoSerial++;clock.removeCallbacks(tick);if(savePoll!=null)clock.removeCallbacks(savePoll);if(sheetMotion!=null){sheetMotion.dispose();sheetMotion=null;}if(detailSheet!=null){android.app.Dialog old=detailSheet;detailSheet=null;old.dismiss();}
        if(page==EDIT&&!isChangingConfigurations()&&!busy&&(editingId==0||!editingImage.equals(originalImage)))TimeVisuals.releaseAsync(getApplicationContext(),editingImage);
        io.shutdownNow();photoIO.shutdownNow();super.onDestroy();}
    private void scheduleClock(){
        clock.removeCallbacks(tick);if(!resumed||page==EDIT)return;
        boolean showSeconds=page==DETAIL&&detailOccurrence!=null&&!detailIsPast&&detailOccurrence.row.timeMinute>=0;
        if(page==LIST&&!history&&composeList!=null)showSeconds=composeList.hasSeconds();
        long now=System.currentTimeMillis();
        Instant boundary=page==LIST?nextTransition:page==DETAIL&&!detailIsPast&&detailOccurrence!=null?
                DateMath.boundary(detailOccurrence.date,detailOccurrence.row.timeMinute,ZoneId.systemDefault()):null;
        if(page==DETAIL&&detailOccurrence!=null&&detailOccurrence.row.kind==DateRecords.ANNIVERSARY){
            DateRecords.Row row=detailOccurrence.row;ZoneId zone=ZoneId.systemDefault();Instant nowInstant=Instant.ofEpochMilli(now);
            boolean started=AnniversaryMath.since(row.anchor,row.timeMinute,nowInstant,zone).started;
            boundary=started?null:row.timeMinute<0?row.anchor.atStartOfDay(zone).toInstant():DateMath.at(row.anchor,row.timeMinute,zone);
        }
        clock.postDelayed(tick,CountdownCadence.delay(now,showSeconds,boundary==null?Long.MAX_VALUE:boundary.toEpochMilli()));
    }
    private int d(int value){return Ui.dp(this,value);}
    private void begin(int next,String title,Runnable back){
        if(scrollLayer!=null)scrollLayer.removeCallbacks(syncVisible);visibleSyncQueued=false;
        generation++;openSerial++;openPending=false;page=next;nextTransition=null;composeList=null;composeEditor=null;composeDetail=null;floatingAdd=null;
        screenRoot=new FrameLayout(this);LinearLayout root=Ui.column(this);screenRoot.addView(root,new FrameLayout.LayoutParams(-1,-1));
        root.addView(TimeChromeCompose.header(this,title));
        body=Ui.contentScroll(this,root);scrollLayer=root.getChildAt(root.getChildCount()-1);Ui.pad(body,18,14,18,next==LIST?104:32);Ui.window(this,screenRoot);
        if(next==EDIT)Motion.enter(root);
        if(next==LIST)scrollLayer.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(resumed&&!visibleSyncQueued){visibleSyncQueued=true;v.postDelayed(syncVisible,80);}});
        scheduleClock();
    }
    private void showList(){if(sheetMotion!=null){sheetMotion.dispose();sheetMotion=null;}detailOrigin=null;if(detailSheet!=null){Dialog old=detailSheet;detailSheet=null;old.dismiss();}detail=null;detailOccurrence=null;begin(LIST,"时间记录",this::finish);
        floatingAdd=FloatingAdd.attach(this,screenRoot,scrollLayer,"添加时间记录",v->add());loadList();}
    private void add(){creationToken=java.util.UUID.randomUUID().toString();showEdit(0,"",LocalDate.now().plusDays(30),-1,DateMath.ONCE,"","","art-life",TimeRandomPhoto.offline(Long.toString(System.nanoTime())),DateRecords.COUNTDOWN,DateRecords.DISPLAY_SIMPLE);randomPhoto(true);}

    private static ListData prepare(List<DateRecords.Row> rows,Instant now,ZoneId zone,int limit){
        ListData result=new ListData();
        PriorityQueue<Occurrence> past=new PriorityQueue<>((a,b)->{
            int order=b.order(zone).compareTo(a.order(zone));return order!=0?order:Long.compare(b.row.id,a.row.id);
        });
        for(DateRecords.Row row:rows){
            if(row.kind==DateRecords.ANNIVERSARY){result.upcoming.add(new Occurrence(row,row.anchor));continue;}
            LocalDate due=DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,zone);
            if(!DateMath.completed(due,row.timeMinute,now,zone))result.upcoming.add(new Occurrence(row,due));
            LocalDate previous=DateMath.latestCompleted(row.anchor,row.cycle,row.timeMinute,now,zone);
            if(previous!=null)past.add(new Occurrence(row,previous));
        }
        result.upcoming.sort(Comparator.comparing((Occurrence x)->x.row.kind==DateRecords.ANNIVERSARY&&x.order(zone).isBefore(now)?now:x.order(zone)).thenComparingLong(x->x.row.id));
        while(!past.isEmpty()&&result.past.size()<limit){
            Occurrence occurrence=past.remove();result.past.add(occurrence);
            if(occurrence.row.cycle!=DateMath.ONCE){
                LocalDate previous=DateMath.previous(occurrence.row.anchor,occurrence.row.cycle,occurrence.date.minusDays(1));
                if(previous!=null)past.add(new Occurrence(occurrence.row,previous));
            }
        }
        result.more=!past.isEmpty();return result;
    }
    private void loadList(){
        if(io.isShutdown()||openPending)return;int ticket=++generation,take=historyLimit;Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();
        io.execute(()->{if(ticket!=generation)return;try{
            ListData data=prepare(DateRecords.get(this).all(now.atZone(zone).toLocalDate()),now,zone,take);
            runOnUiThread(()->{if(ticket==generation&&(page==LIST||page==DETAIL)&&!isFinishing()&&!isDestroyed())renderList(data,now);});
        }catch(RuntimeException e){runOnUiThread(()->{if(ticket==generation&&(page==LIST||page==DETAIL)){composeList=null;body.removeAllViews();Ui.add(body,TimeChromeCompose.error(this,"时间记录暂时无法读取"),10);}});}});
    }
    private void renderList(ListData data,Instant now){
        nextTransition=null;
        for(Occurrence occurrence:data.upcoming){
            DateRecords.Row row=occurrence.row;ZoneId zone=ZoneId.systemDefault();
            Instant boundary=row.kind==DateRecords.ANNIVERSARY?(row.timeMinute<0?occurrence.date.atStartOfDay(zone).toInstant():DateMath.at(occurrence.date,row.timeMinute,zone)):
                    DateMath.boundary(occurrence.date,row.timeMinute,zone);
            if(boundary.isAfter(now)&&(nextTransition==null||boundary.isBefore(nextTransition)))nextTransition=boundary;
        }
        List<Occurrence> chosen=history?data.past:data.upcoming;
        ArrayList<TimeListEntry> cards=new ArrayList<>();
        for(Occurrence occurrence:chosen)cards.add(new TimeListEntry(occurrence.row,occurrence.date,history));
        if(composeList==null){
            body.removeAllViews();
            composeList=new TimeComposeList(this,history,cards,history&&data.more,
                value->{if(history!=value){openSerial++;openPending=false;history=value;historyLimit=40;animateList=true;loadList();}},
                ()->{historyLimit+=40;animateList=false;loadList();},
                this::openFromList,now);
            Ui.add(body,composeList.getView(),4);
        }else composeList.updateEntries(history,cards,history&&data.more,now);
        animateList=false;scheduleClock();
    }
    static final class CardParts {
        final String value,unit,seconds;
        CardParts(String value,String unit,String seconds){this.value=value;this.unit=unit;this.seconds=seconds;}
    }
    static CardParts cardParts(DateRecords.Row row,LocalDate date,boolean past,Instant now){
        Occurrence occurrence=new Occurrence(row,date);ZoneId zone=ZoneId.systemDefault();LocalDate today=now.atZone(zone).toLocalDate();
        if(row.kind==DateRecords.ANNIVERSARY){
            AnniversaryMath.Span elapsed=AnniversaryMath.since(row.anchor,row.timeMinute,now,zone);
            if(elapsed.started){String clock=row.timeMinute<0?"":twoDigits(elapsed.hours)+":"+twoDigits(elapsed.minutes)+":"+twoDigits(elapsed.seconds);
                return elapsed.days==0?new CardParts("今天","",clock):new CardParts(Long.toString(elapsed.days),"天 · 已过",clock);}
        }
        if(row.timeMinute<0){long days=ChronoUnit.DAYS.between(today,occurrence.date);
            return days==0?new CardParts("今天","",""):new CardParts(Long.toString(Math.abs(days)),days<0?"天前":"天","");}
        long seconds=Math.abs(Duration.between(now,DateMath.at(occurrence.date,row.timeMinute,zone)).getSeconds());
        long days=seconds/86400,hours=seconds%86400/3600,minutes=seconds%3600/60,secs=seconds%60;
        if(past){if(days>0)return new CardParts(Long.toString(days),"天前","");if(hours>0)return new CardParts(Long.toString(hours),"小时前","");
            if(minutes>0)return new CardParts(Long.toString(minutes),"分钟前","");return new CardParts("刚刚","","");}
        String clock=twoDigits(hours)+":"+twoDigits(minutes)+":"+twoDigits(secs);
        return days>0?new CardParts(Long.toString(days),"天",clock):new CardParts(occurrence.date.equals(today)?"今天":"明天","",clock);
    }
    private static String twoDigits(long value){return value<10?"0"+value:Long.toString(value);}
    private static String format(LocalDate date,int minute){return DATE.format(date)+(minute<0?" · 全天":String.format(Locale.ROOT,"  %02d:%02d",minute/60,minute%60));}
    private static String distance(Occurrence occurrence,Instant now,boolean past){
        DateRecords.Row row=occurrence.row;ZoneId zone=ZoneId.systemDefault();LocalDate today=now.atZone(zone).toLocalDate();
        if(row.kind==DateRecords.ANNIVERSARY){
            AnniversaryMath.Span span=AnniversaryMath.since(row.anchor,row.timeMinute,now,zone);
            if(span.started){
                if(row.timeMinute<0)return span.days+" 天";
                String clock=twoDigits(span.hours)+":"+twoDigits(span.minutes)+":"+twoDigits(span.seconds);
                return span.days>0?span.days+" 天 "+clock:clock;
            }
        }
        if(row.timeMinute<0){
            long days=ChronoUnit.DAYS.between(today,occurrence.date);
            return days==0?"今天":days>0?days+" 天后":(-days)+" 天前";
        }
        long seconds=Math.abs(Duration.between(now,DateMath.at(occurrence.date,row.timeMinute,zone)).getSeconds());
        long days=seconds/86400,hours=seconds%86400/3600,minutes=seconds%3600/60,secs=seconds%60;
        if(past){if(days>0)return days+" 天前";if(hours>0)return hours+" 小时前";if(minutes>0)return minutes+" 分钟前";return "刚刚";}
        return days>0?String.format(Locale.ROOT,"%d 天 %02d:%02d:%02d",days,hours,minutes,secs):String.format(Locale.ROOT,"%02d:%02d:%02d",hours,minutes,secs);
    }
    private void openFromList(TimeListEntry entry){
        if(page!=LIST||isFinishing()||isDestroyed())return;
        int ticket=++openSerial;openPending=true;
        long id=entry.getRow().id;LocalDate historic=entry.getPast()?entry.getDate():null;
        android.graphics.Rect bounds=entry.getSourceBounds();
        if(!Motion.enabled()||bounds==null||bounds.width()<=0||bounds.height()<=0||
                (getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0){loadDetail(id,historic);return;}
        View decor=getWindow().getDecorView();
        if(bounds.left<0||bounds.top<0||bounds.right>decor.getWidth()||bounds.bottom>decor.getHeight()){loadDetail(id,historic);return;}
        if(floatingAdd!=null&&floatingAdd.isShown()){
            int[] pos=new int[2];floatingAdd.getLocationInWindow(pos);
            android.graphics.Rect button=new android.graphics.Rect(pos[0],pos[1],pos[0]+floatingAdd.getWidth(),pos[1]+floatingAdd.getHeight());
            if(android.graphics.Rect.intersects(bounds,button)){loadDetail(id,historic);return;}
        }
        float scale=Math.min(1f,(float)Math.sqrt(2000000d/((double)bounds.width()*bounds.height())));
        android.graphics.Bitmap image;
        try{image=android.graphics.Bitmap.createBitmap(Math.max(1,Math.round(bounds.width()*scale)),Math.max(1,Math.round(bounds.height()*scale)),android.graphics.Bitmap.Config.ARGB_8888);}
        catch(IllegalArgumentException|OutOfMemoryError unavailable){loadDetail(id,historic);return;}
        java.util.concurrent.atomic.AtomicBoolean handled=new java.util.concurrent.atomic.AtomicBoolean();
        Runnable timeout=()->{if(handled.compareAndSet(false,true)&&ticket==openSerial&&page==LIST&&resumed&&!isFinishing()&&!isDestroyed())loadDetail(id,historic);};
        clock.postDelayed(timeout,500);
        try{android.view.PixelCopy.request(getWindow(),bounds,image,result->{
            if(!handled.compareAndSet(false,true))return;clock.removeCallbacks(timeout);
            if(ticket!=openSerial||page!=LIST||!resumed||isFinishing()||isDestroyed())return;
            TimeSheetMotion.Origin origin=null;
            if(result==android.view.PixelCopy.SUCCESS){int[] offset=new int[2];decor.getLocationOnScreen(offset);android.graphics.Rect screen=new android.graphics.Rect(bounds);screen.offset(offset[0],offset[1]);
                origin=new TimeSheetMotion.Origin(screen,image,entry.getRow().revision,id,entry.getDate(),entry.getPast());}
            loadDetail(id,historic,origin);
        },clock);}catch(IllegalArgumentException|IllegalStateException failure){clock.removeCallbacks(timeout);if(handled.compareAndSet(false,true)&&ticket==openSerial)loadDetail(id,historic);}
    }
    private void loadDetail(long id,LocalDate historicDate){loadDetail(id,historicDate,null);}
    private void loadDetail(long id,LocalDate historicDate,TimeSheetMotion.Origin origin){
        int ticket=++generation,request=openSerial;io.execute(()->{try{DateRecords.Row row=DateRecords.get(this).find(id);runOnUiThread(()->{
            if(request==openSerial)openPending=false;
            if(ticket!=generation||isFinishing()||isDestroyed())return;
            if(row==null){Toast.makeText(this,"记录已不存在",Toast.LENGTH_SHORT).show();showList();}else showDetail(row,historicDate,origin);
        });}catch(RuntimeException e){runOnUiThread(()->{if(request==openSerial)openPending=false;if(ticket==generation)Toast.makeText(this,"无法读取记录",Toast.LENGTH_SHORT).show();});}});
    }
    private void showDetail(DateRecords.Row row,LocalDate historicDate,TimeSheetMotion.Origin origin){
        // The list remains underneath the dialog, including when arriving from the editor or a restored state.
        boolean fromList=page==LIST&&screenRoot!=null;
        if(!fromList)showList();
        if(sheetMotion!=null){sheetMotion.dispose();sheetMotion=null;}
        if(detailSheet!=null){Dialog old=detailSheet;detailSheet=null;old.dismiss();}
        detailOrigin=fromList&&origin!=null&&row.revision.equals(origin.revision)?origin:null;
        composeDetail=null;detail=row;Instant now=Instant.now();boolean anniversary=row.kind==DateRecords.ANNIVERSARY;
        LocalDate due=anniversary?row.anchor:historicDate!=null?historicDate:DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,ZoneId.systemDefault());
        detailOccurrence=new Occurrence(row,due);detailIsPast=!anniversary&&DateMath.completed(due,row.timeMinute,now,ZoneId.systemDefault());page=DETAIL;
        // Compose's window recomposer resolves owners from the dialog decor, not just
        // its child ComposeViews. ComponentDialog installs lifecycle and saved state
        // owners before attaching the content and tears them down on dismissal.
        Dialog sheet=new ComponentDialog(this);detailSheet=sheet;sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout layer=new FrameLayout(this);View scrim=new View(this);scrim.setBackgroundColor(0x70000000);scrim.setClickable(true);scrim.setContentDescription("关闭时间详情");
        layer.addView(scrim,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout panel=Ui.column(this);Ui.pad(panel,18,4,18,12);panel.setBackground(Glass.opaqueSurface(this,Ui.surface(this),29));panel.setClipToOutline(true);
        panel.setClickable(true);panel.setAccessibilityPaneTitle("时间详情");scrim.setOnClickListener(v->closeDetailSheet(sheet,panel));
        panel.setOnApplyWindowInsetsListener((v,in)->{Insets safe=in.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.displayCutout());
            v.setPadding(d(18)+safe.left,d(4),d(18)+safe.right,d(12)+safe.bottom);return in;});
        panel.addView(TimeChromeCompose.detailHeader(this,()->closeDetailSheet(sheet,panel),
                amount->{if(sheetMotion!=null&&detailSheet==sheet)sheetMotion.drag(amount);},()->settleSheet(panel)),
                new LinearLayout.LayoutParams(-1,-2));
        TimeRandomPhoto.Credit attribution=TimeImageChoice.isNone(row.imageUri)?null:TimeRandomPhoto.credit(this,row.imageUri,photoSeed(row.id,row.icon));
        composeDetail=new TimeDetailCompose(this,row.name,
                distance(detailOccurrence,now,detailIsPast),format(due,row.timeMinute),
                anniversary?"":DateMath.cycleLabel(row.cycle),row.note,
                !anniversary&&row.displayMode!=DateRecords.DISPLAY_SIMPLE&&row.createdAt==0&&!detailIsPast,attribution==null?"":attribution.label,row.displayMode,
                photoSeed(row.id,row.icon),row.imageUri,bounds->{if(sheetMotion!=null&&detailSheet==sheet)sheetMotion.target(bounds);},
                ()->{if(busy)return;DateRecords.Row current=detail;if(current!=null){edit(current);closeDetailSheet(sheet,panel);}},
                ()->{DateRecords.Row current=detail;if(current!=null)calendar(current,detailOccurrence!=null?detailOccurrence.date:due);},
                ()->{if(busy)return;DateRecords.Row current=detail;if(current!=null)confirmDelete(current);},
                ()->{DateRecords.Row current=detail;Occurrence occurrence=detailOccurrence;TimeDetailCompose target=composeDetail;
                    if(current!=null&&occurrence!=null&&target!=null)startProgress(current,occurrence.date,sheet,target);},
                ()->{if(attribution!=null)WebOpener.open(this,attribution.url);},
                mode->{DateRecords.Row current=detail;TimeDetailCompose target=composeDetail;
                    if(current!=null&&target!=null)changeDisplay(current,mode,sheet,target);});
        panel.addView(composeDetail.getView(),new LinearLayout.LayoutParams(-1,0,1));
        android.graphics.Rect bounds=getWindowManager().getCurrentWindowMetrics().getBounds();boolean landscape=bounds.width()>bounds.height();
        int panelWidth=Math.min(bounds.width(),d(680)),panelHeight=Math.min(d(710),Math.round(bounds.height()*(landscape?.88f:.73f)));
        layer.addView(panel,new FrameLayout.LayoutParams(panelWidth,panelHeight,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        sheet.setContentView(layer);sheet.setCanceledOnTouchOutside(false);sheet.setOnDismissListener(ignored->{
            if(detailSheet!=sheet)return;if(sheetMotion!=null){sheetMotion.dispose();sheetMotion=null;}detailOrigin=null;detailSheet=null;composeDetail=null;
            if(page==DETAIL&&!isFinishing()&&!isDestroyed()){page=LIST;detail=null;detailOccurrence=null;loadList();scheduleClock();}
        });
        sheet.setOnKeyListener((dialog,key,event)->{if(key==android.view.KeyEvent.KEYCODE_BACK){if(event.getAction()==android.view.KeyEvent.ACTION_UP)closeDetailSheet(sheet,panel);return true;}return false;});
        Window w=sheet.getWindow();if(w==null){detailSheet=null;page=LIST;return;}
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setBackgroundDrawable(Ui.shape(this,Color.TRANSPARENT,0));w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        w.setDecorFitsSystemWindows(false);w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(Color.TRANSPARENT);w.setNavigationBarContrastEnforced(false);
        sheetMotion=new TimeSheetMotion(w,layer,panel,scrim,composeDetail,detailOrigin);
        sheet.show();w.setLayout(-1,-1);
        WindowInsetsController bars=w.getDecorView().getWindowInsetsController();int light=WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(bars!=null)bars.setSystemBarsAppearance(Color.luminance(Ui.surface(this))>.5f?light:0,light);
        panel.requestApplyInsets();sheetMotion.start();
        scheduleClock();
    }
    private void settleSheet(View panel){if(sheetMotion!=null){sheetMotion.settle();return;}panel.animate().cancel();if(!Motion.enabled()){panel.setTranslationY(0);return;}
        panel.animate().translationY(0).setDuration(170).setInterpolator(Motion.EASE_OUT).start();}
    private void closeDetailSheet(Dialog sheet,View panel){
        if(!sheet.isShowing())return;
        if(sheetMotion!=null&&detailSheet==sheet){
            android.graphics.Rect source=null;boolean unchanged=page==DETAIL&&detailOrigin!=null&&detail!=null&&detail.revision.equals(detailOrigin.revision);
            if(unchanged&&composeList!=null){source=composeList.boundsFor(detailOrigin.id,detailOrigin.date,detailOrigin.past);if(source!=null){int[] offset=new int[2];getWindow().getDecorView().getLocationOnScreen(offset);source.offset(offset[0],offset[1]);}}
            sheetMotion.close(source,unchanged,()->{if(sheet.isShowing())sheet.dismiss();});return;
        }
        panel.animate().cancel();
        if(!Motion.enabled()){sheet.dismiss();return;}
        panel.animate().translationY(Math.max(d(36),panel.getHeight())).alpha(.9f).setDuration(180).setInterpolator(Motion.EASE_OUT).withEndAction(()->{if(sheet.isShowing())sheet.dismiss();}).start();
    }
    private void changeDisplay(DateRecords.Row row,int mode,Dialog owner,TimeDetailCompose target){
        if(busy||mode==row.displayMode||!DateRecords.validDisplay(mode))return;
        busy=true;target.modeLoading();
        io.execute(()->{
            boolean changed=false;DateRecords.Row fresh=null;
            try{DateRecords records=DateRecords.get(this);changed=records.setDisplayMode(row.id,row.revision,mode);if(changed)fresh=records.find(row.id);}
            catch(RuntimeException ignored){}
            boolean ok=changed;DateRecords.Row saved=fresh;
            runOnUiThread(()->{
                busy=false;if(isFinishing()||isDestroyed())return;
                boolean same=detailSheet==owner&&composeDetail==target&&page==DETAIL&&detail!=null&&detail.id==row.id;
                if(ok&&saved!=null){
                    if(same){
                        detail=saved;
                        if(detailOccurrence!=null)detailOccurrence=new Occurrence(saved,detailOccurrence.date);
                        target.modeSucceeded(saved.displayMode,saved.kind!=DateRecords.ANNIVERSARY&&saved.displayMode!=DateRecords.DISPLAY_SIMPLE&&saved.createdAt==0&&!detailIsPast);
                    }
                    if(page==LIST||page==DETAIL)loadList();
                }else if(same){target.modeFailed();Toast.makeText(this,"记录已变更，请重新打开",Toast.LENGTH_SHORT).show();loadDetail(row.id,null);}
                else Toast.makeText(this,"未能保存展示方式",Toast.LENGTH_SHORT).show();
            });
        });
    }
    private void startProgress(DateRecords.Row row,LocalDate occurrence,Dialog owner,TimeDetailCompose target){
        if(busy)return;busy=true;target.startLoading();
        io.execute(()->{
            boolean changed=false;DateRecords.Row fresh=null;
            try{DateRecords records=DateRecords.get(this);changed=records.setProgressStart(row.id,row.revision,occurrence);if(changed)fresh=records.find(row.id);}
            catch(RuntimeException ignored){}
            boolean ok=changed;DateRecords.Row saved=fresh;
            runOnUiThread(()->{
                busy=false;if(isFinishing()||isDestroyed())return;
                boolean same=detailSheet==owner&&composeDetail==target&&page==DETAIL&&detail!=null&&detail.id==row.id;
                if(ok&&saved!=null){
                    if(same){detail=saved;detailOccurrence=new Occurrence(saved,occurrence);target.startSucceeded();}
                    if(page==LIST||page==DETAIL)loadList();
                }else if(same){target.startFailed();Toast.makeText(this,"记录已变更或目标已到期，请重新打开",Toast.LENGTH_LONG).show();loadDetail(row.id,null);}
                else Toast.makeText(this,"未能设置进度起点",Toast.LENGTH_SHORT).show();
            });
        });
    }
    private void calendar(DateRecords.Row row,LocalDate due){
        boolean allDay=row.timeMinute<0;long start=allDay?due.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli():DateMath.at(due,row.timeMinute,ZoneId.systemDefault()).toEpochMilli();
        Intent i=new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI);
        i.putExtra(CalendarContract.Events.TITLE,"时间记录 · "+row.name);i.putExtra(CalendarContract.Events.DESCRIPTION,"由墨记添加。日期修改后，请手动更新此日历事件。");
        i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start);i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+(allDay?86_400_000L:30*60*1000L));i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,allDay);
        try{startActivity(i);}catch(ActivityNotFoundException missing){Toast.makeText(this,"未找到支持添加事件的日历应用",Toast.LENGTH_LONG).show();}
    }
    private void edit(DateRecords.Row row){creationToken="";showEdit(row.id,row.revision,row.anchor,row.timeMinute,row.cycle,row.name,row.note,row.icon,row.imageUri,row.kind,row.displayMode);}
    private void showEdit(long id,String revision,LocalDate date,int minute,int cycle,String name,String note,String icon,String image,int kind,int display){
        photoSerial++;randomLoading=false;
        if(id==0&&creationToken.isEmpty())creationToken=java.util.UUID.randomUUID().toString();
        editingId=id;editingRevision=revision;editingDate=date;editingCycle=cycle;editingKind=kind;originalKind=kind;editingDisplay=DateRecords.validDisplay(display)?display:DateRecords.DISPLAY_SIMPLE;originalDisplay=editingDisplay;originalDate=date;originalTime=minute;originalCycle=cycle;originalName=name;originalNote=note;
        editingIcon=TimeVisuals.validIcon(icon)?icon:"clock";originalIcon=editingIcon;editingImage=image==null?"":image;originalImage=editingImage;
        begin(EDIT,id==0?"添加时间记录":"编辑时间记录",this::leaveEditor);
        composeEditor=new TimeEditorCompose(this,name,note,DATE.format(editingDate),minute,editingKind,editingCycle,editingDisplay,
                editingImage,photoSeed(editingId,editingIcon),
                value->editingKind=value,value->editingCycle=value,value->editingDisplay=value,
                this::pickDate,()->randomPhoto(false),this::chooseImage,this::clearImage,this::save);
        Ui.add(body,composeEditor.getView(),0);
        String key=saveKey(id,revision,creationToken);PendingSave pending=SAVES.get(key);if(pending!=null)watchSave(key,pending);
    }
    private void paintVisuals(){
        if(composeEditor!=null)composeEditor.updateImage(editingImage,photoSeed(editingId,editingIcon),randomLoading);
    }
    private static String photoSeed(long id,String icon){return id>0?"time-record-"+id:icon;}
    private void releaseDraft(String value){if(value!=null&&!value.isEmpty()&&(editingId==0||!value.equals(originalImage)))TimeVisuals.releaseAsync(getApplicationContext(),value);}
    private void randomPhoto(boolean automatic){
        if(busy||page!=EDIT||photoIO.isShutdown())return;
        String before=editingImage,fallback=TimeRandomPhoto.offline(java.util.UUID.randomUUID().toString());
        editingImage=fallback;if(automatic&&editingId==0&&originalImage.equals(before))originalImage=fallback;
        if(!before.equals(fallback))releaseDraft(before);
        randomLoading=true;int ticket=++photoSerial;paintVisuals();android.content.Context app=getApplicationContext();
        photoIO.execute(()->{if(ticket!=photoSerial||Thread.currentThread().isInterrupted())return;String result=TimeRandomPhoto.fetch(app);clock.post(()->{
            boolean active=ticket==photoSerial&&page==EDIT&&!busy&&!stateSaved&&!isFinishing()&&!isDestroyed()&&editingImage.equals(fallback);
            if(result!=null){if(active){editingImage=result;if(automatic&&editingId==0&&originalImage.equals(fallback))originalImage=result;releaseDraft(fallback);}
                else TimeVisuals.releaseAsync(app,result);}
            if(ticket==photoSerial&&page==EDIT&&!isDestroyed()){randomLoading=false;if(!stateSaved&&!busy)paintVisuals();}
        });});
    }
    private void chooseImage(){
        if(busy)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,302);}catch(ActivityNotFoundException missing){Toast.makeText(this,"未找到图片选择器",Toast.LENGTH_SHORT).show();}
    }
    private void clearImage(){
        if(busy||page!=EDIT||TimeImageChoice.isNone(editingImage))return;
        String previous=editingImage;photoSerial++;randomLoading=false;editingImage=TimeImageChoice.NONE;
        releaseDraft(previous);paintVisuals();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==302&&result==RESULT_OK&&page==EDIT&&!busy&&data!=null){Uri uri=data.getData();
            if(uri!=null&&"content".equals(uri.getScheme())){String old=editingImage;photoSerial++;randomLoading=false;editingImage=uri.toString();if(!old.equals(editingImage))releaseDraft(old);paintVisuals();}}
    }
    private int readTime(){return composeEditor==null?-1:composeEditor.getTime();}
    private void pickDate(){GlassCalendar.show(this,body,editingDate,LocalDate.of(1900,1,1),LocalDate.of(2100,12,31),value->{
        editingDate=value;if(composeEditor!=null)composeEditor.updateDate(DATE.format(value));
    });}
    private void save(){
        if(busy||composeEditor==null)return;String name=composeEditor.getName().trim(),note=composeEditor.getNote();
        if(name.isEmpty()){composeEditor.showNameError();return;}int minute=readTime();
        if(minute==-2){Toast.makeText(this,"请输入有效时间：小时 0–23，分钟 0–59",Toast.LENGTH_LONG).show();return;}
        long id=editingId;String revision=editingRevision,token=creationToken;LocalDate date=editingDate;int kind=editingKind,cycle=kind==DateRecords.ANNIVERSARY?DateMath.ONCE:editingCycle,display=editingDisplay;String icon=editingIcon,image=editingImage,oldImage=originalImage;
        try{if(!image.isEmpty()&&!image.equals(oldImage))TimeVisuals.persist(this,image);}catch(SecurityException denied){Toast.makeText(this,"无法长期访问该图片，请从文件中重新选择",Toast.LENGTH_LONG).show();return;}
        String key=saveKey(id,revision,token);PendingSave job=new PendingSave(),prior=SAVES.putIfAbsent(key,job);
        if(prior!=null){watchSave(key,prior);return;}watchSave(key,job);
        android.content.Context app=getApplicationContext();
        SAVE_IO.execute(()->{try{job.id=DateRecords.get(app).save(id,revision,name,date,minute,cycle,note,icon,image,kind,token,display);job.error=null;
                if(!oldImage.equals(image))TimeVisuals.releaseIfUnused(app,oldImage);
            }catch(RuntimeException e){job.error=e.getMessage()==null?"保存失败":e.getMessage();}
            finally{job.done=true;}});
    }
    private static String saveKey(long id,String revision,String token){return id==0?"new:"+token:"edit:"+id+":"+revision;}
    private void watchSave(String key,PendingSave job){
        if(busy)return;busy=true;hideKeyboard();View blocker=new View(this);blocker.setClickable(true);blocker.setFocusableInTouchMode(true);
        blocker.setContentDescription("正在保存时间记录");screenRoot.addView(blocker,new FrameLayout.LayoutParams(-1,-1));blocker.requestFocus();
        savePoll=new Runnable(){public void run(){
            if(isDestroyed()||isFinishing()||page!=EDIT||!key.equals(saveKey(editingId,editingRevision,creationToken)))return;
            if(!resumed||stateSaved)return;
            if(!job.done){clock.postDelayed(this,200);return;}
            savePoll=null;busy=false;screenRoot.removeView(blocker);SAVES.remove(key,job);
            if(job.error!=null){Toast.makeText(TimeActivity.this,job.error,Toast.LENGTH_LONG).show();return;}
            hideKeyboard();loadDetail(job.id,null);
        }};clock.post(savePoll);
    }
    private void confirmDelete(DateRecords.Row row){
        GlassDialogs.show(GlassDialogs.builder(this).setTitle("删除这个时间记录？").setMessage(row.cycle==DateMath.ONCE?"已添加到系统日历的事件不会被删除。":"将删除这条重复记录及其历史；系统日历中的事件不会被删除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->{
                if(busy)return;busy=true;io.execute(()->{boolean deleted=false;try{deleted=DateRecords.get(this).remove(row.id,row.revision);if(deleted)TimeVisuals.releaseIfUnused(this,row.imageUri);}catch(RuntimeException ignored){}
                    boolean ok=deleted;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;if(ok)showList();else Toast.makeText(this,"记录已变更或删除失败",Toast.LENGTH_SHORT).show();});});
            }));
    }
    private void hideKeyboard(){InputMethodManager ime=getSystemService(InputMethodManager.class);View focus=getCurrentFocus();if(ime!=null&&focus!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);}
    private void leaveEditor(){
        if(busy||composeEditor==null)return;boolean changed=!composeEditor.getName().equals(originalName)||!composeEditor.getNote().equals(originalNote)
                ||!editingDate.equals(originalDate)||readTime()!=originalTime||editingCycle!=originalCycle||editingKind!=originalKind||editingDisplay!=originalDisplay||!editingIcon.equals(originalIcon)||!editingImage.equals(originalImage);
        if(changed){GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->exitEditor()));}else exitEditor();
    }
    private void exitEditor(){photoSerial++;randomLoading=false;releaseDraft(editingImage);hideKeyboard();if(editingId==0)showList();else loadDetail(editingId,detailIsPast&&detailOccurrence!=null?detailOccurrence.date:null);}
    @Override public void onBackPressed(){if(GlassCalendar.dismiss(this)||GlassMenu.dismiss(this))return;if(page==LIST&&openPending){openPending=false;openSerial++;generation++;return;}if(page==EDIT)leaveEditor();else if(page==DETAIL)showList();else super.onBackPressed();}
}
