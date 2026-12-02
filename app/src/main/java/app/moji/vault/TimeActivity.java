package app.moji.vault;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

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
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final List<LiveCard> liveCards=new ArrayList<>();
    private final List<RollingCount> changedCounts=new ArrayList<>();
    private final Rect visibleRect=new Rect();
    private boolean resumed,visibleSyncQueued;
    private ValueAnimator countMotion;
    private final Runnable tick=this::updateClock;
    private final Runnable syncVisible=this::refreshVisible;
    private void refreshVisible(){
        visibleSyncQueued=false;if(!resumed||page!=LIST)return;
        Instant now=Instant.now();for(LiveCard card:liveCards)if(card.visible())card.update(now,false,null);
    }
    private void updateClock(){
        Instant now=Instant.now();boolean reload=false;changedCounts.clear();
        if(page==LIST){
            if(nextTransition!=null&&!now.isBefore(nextTransition)){nextTransition=null;reload=true;}
            for(LiveCard card:liveCards)if(card.visible())card.update(now,true,changedCounts);
            if(reload)loadList();
        }else if(page==DETAIL&&detailCount!=null&&detailOccurrence!=null){
            if(detailCount.setValue(distance(detailOccurrence,now,detailIsPast),true))changedCounts.add(detailCount);
            if(!detailIsPast&&DateMath.completed(detailOccurrence.date,detailOccurrence.row.timeMinute,now,ZoneId.systemDefault()))loadDetail(detailOccurrence.row.id,null);
        }
        animateCounts();scheduleClock();
    }
    private int page=LIST,historyLimit=40;
    private volatile int generation;
    private boolean history,busy,animateList=true;
    private long editingId;
    private String editingRevision="";
    private LocalDate editingDate,originalDate;
    private int editingCycle,originalCycle,originalTime;
    private String originalName="",originalNote="";
    private String editingIcon="clock",originalIcon="clock",editingImage="",originalImage="";
    private EditText nameField,noteField,hourField,minuteField;
    private Switch exactTime;
    private HorizontalScrollView visualScroll;
    private TextView dateField;
    private RollingCount detailCount;
    private Instant nextTransition;
    private LinearLayout body,bar,cycleGroup,timeInputs,visualGroup;
    private FrameLayout screenRoot;private View scrollLayer;
    private DateRecords.Row detail;
    private Occurrence detailOccurrence;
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
    private final class LiveCard {
        final Occurrence occurrence;final boolean past;final RollingCount value,seconds;final TextView unit;
        LiveCard(Occurrence occurrence,boolean past,RollingCount value,TextView unit,RollingCount seconds){this.occurrence=occurrence;this.past=past;this.value=value;this.unit=unit;this.seconds=seconds;}
        boolean visible(){return value.isShown()&&value.getGlobalVisibleRect(visibleRect);}
        void update(Instant now,boolean animate,List<RollingCount> changed){
            CardParts parts=cardParts(occurrence,now,past);
            if(value.setValue(parts.value,animate)&&changed!=null)changed.add(value);
            if(!parts.unit.contentEquals(unit.getText()))unit.setText(parts.unit);
            seconds.setVisibility(parts.seconds.isEmpty()?View.GONE:View.VISIBLE);
            if(seconds.setValue(parts.seconds,animate)&&changed!=null)changed.add(seconds);
        }
    }
    /** Only changed digits roll; all visible counts share one brief animation. */
    private final class RollingCount extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final boolean centered;
        final Paint.FontMetrics metrics=new Paint.FontMetrics();
        String value="",previous="";float phase=1f;
        RollingCount(int sp,boolean centered){this(sp,centered,Ui.fg(TimeActivity.this));}
        RollingCount(int sp,boolean centered,int color){
            super(TimeActivity.this);this.centered=centered;paint.setColor(color);
            paint.setTextSize(sp*getResources().getDisplayMetrics().scaledDensity);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            paint.setFontFeatureSettings("tnum");setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        boolean setValue(String next,boolean animate){
            if(next.equals(value))return false;previous=value;value=next;setContentDescription(next);
            if(Math.abs(paint.measureText(previous)-paint.measureText(value))>.5f)requestLayout();
            boolean roll=animate&&ValueAnimator.areAnimatorsEnabled()&&previous.length()==value.length()&&isShown()&&getGlobalVisibleRect(visibleRect);
            phase=roll?0f:1f;invalidate();return roll;
        }
        void setPhase(float value){phase=value;invalidate();}
        @Override protected void onMeasure(int width,int height){
            paint.getFontMetrics(metrics);int w=(int)Math.ceil(paint.measureText(value))+d(2),h=(int)Math.ceil(metrics.descent-metrics.ascent)+d(4);
            setMeasuredDimension(resolveSize(w,width),resolveSize(h,height));
        }
        @Override protected void onDraw(Canvas canvas){
            paint.getFontMetrics(metrics);float textWidth=paint.measureText(value);
            float x=centered?(getWidth()-textWidth)/2f:getWidth()-textWidth;
            float baseline=(getHeight()-metrics.ascent-metrics.descent)/2f,shift=(metrics.descent-metrics.ascent)*.42f;
            canvas.save();canvas.clipRect(0,0,getWidth(),getHeight());
            for(int i=0;i<value.length();i++){
                boolean changed=phase<1f&&previous.length()==value.length()&&previous.charAt(i)!=value.charAt(i)&&Character.isDigit(value.charAt(i));
                if(changed){
                    paint.setAlpha(Math.round(255*(1f-phase)));canvas.drawText(previous,i,i+1,x,baseline+phase*shift,paint);
                    paint.setAlpha(Math.round(255*phase));canvas.drawText(value,i,i+1,x,baseline-(1f-phase)*shift,paint);
                }else{paint.setAlpha(255);canvas.drawText(value,i,i+1,x,baseline,paint);}
                x+=paint.measureText(value,i,i+1);
            }
            paint.setAlpha(255);canvas.restore();
        }
    }
    private void animateCounts(){
        if(changedCounts.isEmpty())return;
        if(countMotion!=null)countMotion.cancel();
        List<RollingCount> visible=new ArrayList<>(changedCounts);countMotion=ValueAnimator.ofFloat(0f,1f);countMotion.setDuration(220);countMotion.setInterpolator(Motion.EASE_OUT);
        countMotion.addUpdateListener(a->{float phase=(float)a.getAnimatedValue();for(RollingCount count:visible)count.setPhase(phase);});countMotion.start();
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state!=null)history=state.getBoolean("history");
        if(state!=null&&state.getInt("page")==EDIT){
            LocalDate day=parseDate(state.getString("date"),LocalDate.now().plusDays(30));
            showEdit(state.getLong("id"),state.getString("revision",""),day,state.getInt("time",-1),state.getInt("cycle"),state.getString("name",""),state.getString("note",""),state.getString("icon","clock"),state.getString("image",""));
            if(exactTime!=null){exactTime.setChecked(state.getBoolean("exact",false));hourField.setText(state.getString("hour","09"));minuteField.setText(state.getString("minute","00"));}
            originalName=state.getString("originalName",originalName);originalNote=state.getString("originalNote",originalNote);
            originalIcon=state.getString("originalIcon",originalIcon);originalImage=state.getString("originalImage",originalImage);
            originalDate=parseDate(state.getString("originalDate"),originalDate);originalTime=state.getInt("originalTime",originalTime);originalCycle=state.getInt("originalCycle",originalCycle);
        }else if(state!=null&&state.getInt("page")==DETAIL&&state.getLong("id")!=0){
            String occurrence=state.getString("occurrence");loadDetail(state.getLong("id"),occurrence==null?null:parseDate(occurrence,null));
        }else if("add".equals(getIntent().getStringExtra("startAction")))add();else showList();
    }
    private static LocalDate parseDate(String value,LocalDate fallback){try{return LocalDate.parse(value);}catch(Exception ignored){return fallback;}}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("page",page);out.putBoolean("history",history);
        if(page==EDIT&&nameField!=null){
            out.putLong("id",editingId);out.putString("revision",editingRevision);out.putString("date",editingDate.toString());
            out.putInt("time",readTime());out.putBoolean("exact",exactTime.isChecked());out.putString("hour",hourField.getText().toString());out.putString("minute",minuteField.getText().toString());
            out.putInt("cycle",editingCycle);out.putString("name",nameField.getText().toString());out.putString("note",noteField.getText().toString());
            out.putString("icon",editingIcon);out.putString("image",editingImage);out.putString("originalIcon",originalIcon);out.putString("originalImage",originalImage);
            out.putString("originalName",originalName);out.putString("originalNote",originalNote);out.putString("originalDate",originalDate.toString());out.putInt("originalTime",originalTime);out.putInt("originalCycle",originalCycle);
        }else if(page==DETAIL&&detail!=null){out.putLong("id",detail.id);if(detailIsPast&&detailOccurrence!=null)out.putString("occurrence",detailOccurrence.date.toString());}
    }
    @Override protected void onResume(){super.onResume();resumed=true;if(page==LIST&&body!=null)loadList();else if(page==DETAIL&&detail!=null)loadDetail(detail.id,detailIsPast&&detailOccurrence!=null?detailOccurrence.date:null);scheduleClock();}
    @Override protected void onPause(){resumed=false;GlassCalendar.dismiss(this);GlassMenu.dismiss(this);clock.removeCallbacks(tick);if(scrollLayer!=null)scrollLayer.removeCallbacks(syncVisible);visibleSyncQueued=false;if(countMotion!=null)countMotion.cancel();for(RollingCount count:changedCounts)count.setPhase(1f);changedCounts.clear();super.onPause();}
    @Override protected void onDestroy(){generation++;clock.removeCallbacks(tick);io.shutdownNow();super.onDestroy();}
    private void scheduleClock(){
        clock.removeCallbacks(tick);if(!resumed||page==EDIT)return;
        boolean showSeconds=page==DETAIL&&detailOccurrence!=null&&!detailIsPast&&detailOccurrence.row.timeMinute>=0;
        if(page==LIST&&!history)for(LiveCard card:liveCards)if(!card.past&&card.occurrence.row.timeMinute>=0){showSeconds=true;break;}
        long now=System.currentTimeMillis();
        Instant boundary=page==LIST?nextTransition:page==DETAIL&&!detailIsPast&&detailOccurrence!=null?
                DateMath.boundary(detailOccurrence.date,detailOccurrence.row.timeMinute,ZoneId.systemDefault()):null;
        clock.postDelayed(tick,CountdownCadence.delay(now,showSeconds,boundary==null?Long.MAX_VALUE:boundary.toEpochMilli()));
    }
    private int d(int value){return Ui.dp(this,value);}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:d(w),h<0?h:d(h));}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView small(String value,int size){TextView v=Ui.label(this,value,size,false);v.setTextColor(Ui.mutedColor(this));return v;}
    private ToolIcon icon(String name,int color,int size){return new ToolIcon(this,name,color,size);}
    private void begin(int next,String title,Runnable back){
        if(scrollLayer!=null)scrollLayer.removeCallbacks(syncVisible);visibleSyncQueued=false;
        generation++;page=next;nextTransition=null;liveCards.clear();detailCount=null;nameField=null;noteField=null;dateField=null;cycleGroup=null;visualGroup=null;visualScroll=null;exactTime=null;hourField=null;minuteField=null;
        screenRoot=new FrameLayout(this);LinearLayout root=Ui.column(this);screenRoot.addView(root,new FrameLayout.LayoutParams(-1,-1));
        bar=Ui.row(this);Ui.pad(bar,18,4,18,4);bar.setMinimumHeight(d(60));
        TextView label=Ui.label(this,title,21,true);label.setAccessibilityHeading(true);bar.addView(label,weight());root.addView(bar);
        body=Ui.contentScroll(this,root);scrollLayer=root.getChildAt(root.getChildCount()-1);Ui.pad(body,18,14,18,next==LIST?104:32);Ui.window(this,screenRoot);
        if(next==LIST)scrollLayer.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(resumed&&!visibleSyncQueued){visibleSyncQueued=true;v.postDelayed(syncVisible,80);}});
        scheduleClock();
    }
    private void toolbar(String name,String description,Runnable action){
        ToolIcon button=icon(name,Ui.fg(this),20);button.setContentDescription(description);button.setFocusable(true);
        button.setBackground(Glass.control(this,Ui.surface(this),24));button.setOnClickListener(v->action.run());bar.addView(button,lp(44,44));
    }
    private void showList(){detail=null;detailOccurrence=null;begin(LIST,"时间记录",this::finish);FloatingAdd.attach(this,screenRoot,scrollLayer,"添加时间记录",v->add());loadList();}
    private void add(){showEdit(0,"",LocalDate.now().plusDays(30),-1,DateMath.ONCE,"","","art-life","");}

    private static ListData prepare(List<DateRecords.Row> rows,Instant now,ZoneId zone,int limit){
        ListData result=new ListData();
        PriorityQueue<Occurrence> past=new PriorityQueue<>((a,b)->{
            int order=b.order(zone).compareTo(a.order(zone));return order!=0?order:Long.compare(b.row.id,a.row.id);
        });
        for(DateRecords.Row row:rows){
            LocalDate due=DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,zone);
            if(!DateMath.completed(due,row.timeMinute,now,zone))result.upcoming.add(new Occurrence(row,due));
            LocalDate previous=DateMath.latestCompleted(row.anchor,row.cycle,row.timeMinute,now,zone);
            if(previous!=null)past.add(new Occurrence(row,previous));
        }
        result.upcoming.sort(Comparator.comparing((Occurrence x)->x.order(zone)).thenComparingLong(x->x.row.id));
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
        if(io.isShutdown())return;int ticket=++generation,take=historyLimit;Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();
        io.execute(()->{if(ticket!=generation)return;try{
            ListData data=prepare(DateRecords.get(this).all(now.atZone(zone).toLocalDate()),now,zone,take);
            runOnUiThread(()->{if(ticket==generation&&page==LIST&&!isFinishing()&&!isDestroyed())renderList(data,now);});
        }catch(RuntimeException e){runOnUiThread(()->{if(ticket==generation&&page==LIST){body.removeAllViews();Ui.add(body,Ui.muted(this,"时间记录暂时无法读取"),10);}});}});
    }
    private void renderList(ListData data,Instant now){
        liveCards.clear();body.removeAllViews();nextTransition=null;
        for(Occurrence occurrence:data.upcoming){
            Instant boundary=DateMath.boundary(occurrence.date,occurrence.row.timeMinute,ZoneId.systemDefault());
            if(nextTransition==null||boundary.isBefore(nextTransition))nextTransition=boundary;
        }
        LinearLayout tabs=Ui.row(this);tabs.setBackground(Ui.shape(this,Ui.raised(this),22));Ui.pad(tabs,4,4,4,4);
        for(int i=0;i<2;i++){
            final boolean isHistory=i==1;boolean selected=history==isHistory;
            String title=isHistory?"历史":"即将到来";TextView tab=Ui.label(this,title,14,true);tab.setGravity(Gravity.CENTER);tab.setSelected(selected);
            tab.setTextColor(selected?Ui.onAction(this):Ui.mutedColor(this));tab.setContentDescription(title+(selected?"，已选择":""));Ui.interactive(tab,selected?Ui.action(this):Color.TRANSPARENT,17);
            tab.setOnClickListener(v->{if(history!=isHistory){history=isHistory;historyLimit=40;animateList=true;loadList();}});tabs.addView(tab,new LinearLayout.LayoutParams(0,d(40),1));
        }
        Ui.add(body,tabs,4);
        List<Occurrence> chosen=history?data.past:data.upcoming;
        if(chosen.isEmpty()){
            LinearLayout empty=Ui.card(this);Ui.pad(empty,19,23,19,23);ToolIcon mark=icon(history?"history":"clock",Ui.fg(this),23);
            mark.setBackground(Ui.shape(this,Ui.raised(this),17));empty.addView(mark,lp(48,48));
            Ui.add(empty,Ui.label(this,history?"还没有到期记录":"从一个重要时刻开始",18,true),17);
            TextView hint=small(history?"单次记录到期后会出现在这里；重复记录会保留每次已到期的时间。":"可以只记录日期，也可以精确到时分。",13);hint.setLineSpacing(d(3),1);Ui.add(empty,hint,7);
            if(!history)Ui.add(empty,Ui.button(this,"添加时间记录",true,this::add),18);Ui.add(body,empty,14);
        }else{
            for(int i=0;i<chosen.size();i++)Ui.add(body,card(chosen.get(i),history,now,i),10);
            if(history&&data.more)Ui.add(body,Ui.button(this,"查看更多历史",false,()->{historyLimit+=40;animateList=false;loadList();}),14);
        }
        animateList=false;scheduleClock();
    }
    private View card(Occurrence occurrence,boolean past,Instant now,int index){
        DateRecords.Row row=occurrence.row;LinearLayout card=Ui.row(this);Ui.pad(card,12,11,15,11);card.setMinimumHeight(d(78));
        card.setBackground(Glass.control(this,Ui.surface(this),23));card.setFocusable(true);card.setOnClickListener(v->loadDetail(row.id,past?occurrence.date:null));
        card.addView(TimeVisuals.badge(this,row.icon,row.imageUri,48),lp(48,48));card.addView(new View(this),lp(12,1));
        LinearLayout info=Ui.column(this);TextView title=Ui.label(this,row.name,16,true);title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);
        String date=occurrence.date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))+(row.timeMinute<0?"":String.format(Locale.ROOT,"  %02d:%02d",row.timeMinute/60,row.timeMinute%60))
                +(row.cycle==DateMath.ONCE?"":" · "+DateMath.cycleLabel(row.cycle));
        TextView when=small(date,12);when.setMaxLines(1);when.setEllipsize(TextUtils.TruncateAt.END);Ui.add(info,when,5);card.addView(info,weight());card.addView(new View(this),lp(8,1));
        LinearLayout numbers=Ui.column(this);numbers.setGravity(Gravity.RIGHT);LinearLayout amount=Ui.row(this);amount.setGravity(Gravity.RIGHT|Gravity.BOTTOM);
        RollingCount remaining=new RollingCount(25,false);amount.addView(remaining);TextView unit=small("",11);Ui.pad(unit,3,0,0,2);amount.addView(unit);numbers.addView(amount);
        RollingCount seconds=new RollingCount(11,false,Ui.mutedColor(this));LinearLayout.LayoutParams secondary=new LinearLayout.LayoutParams(-1,-2);secondary.topMargin=d(2);numbers.addView(seconds,secondary);card.addView(numbers);
        LiveCard live=new LiveCard(occurrence,past,remaining,unit,seconds);live.update(now,false,null);liveCards.add(live);
        if(animateList&&ValueAnimator.areAnimatorsEnabled()){
            card.setAlpha(0f);card.setTranslationY(d(7));card.animate().alpha(1f).translationY(0).setStartDelay(Math.min(index,5)*35L).setDuration(210).setInterpolator(Motion.EASE_OUT).start();
        }
        return card;
    }
    private static final class CardParts {
        final String value,unit,seconds;
        CardParts(String value,String unit,String seconds){this.value=value;this.unit=unit;this.seconds=seconds;}
    }
    private static CardParts cardParts(Occurrence occurrence,Instant now,boolean past){
        DateRecords.Row row=occurrence.row;ZoneId zone=ZoneId.systemDefault();LocalDate today=now.atZone(zone).toLocalDate();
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
        if(row.timeMinute<0){
            long days=ChronoUnit.DAYS.between(today,occurrence.date);
            return days==0?"今天":days>0?days+" 天后":(-days)+" 天前";
        }
        long seconds=Math.abs(Duration.between(now,DateMath.at(occurrence.date,row.timeMinute,zone)).getSeconds());
        long days=seconds/86400,hours=seconds%86400/3600,minutes=seconds%3600/60,secs=seconds%60;
        if(past){if(days>0)return days+" 天前";if(hours>0)return hours+" 小时前";if(minutes>0)return minutes+" 分钟前";return "刚刚";}
        return days>0?String.format(Locale.ROOT,"%d 天 %02d:%02d:%02d",days,hours,minutes,secs):String.format(Locale.ROOT,"%02d:%02d:%02d",hours,minutes,secs);
    }
    private void loadDetail(long id,LocalDate historicDate){
        int ticket=++generation;io.execute(()->{try{DateRecords.Row row=DateRecords.get(this).find(id);runOnUiThread(()->{
            if(ticket!=generation||isFinishing()||isDestroyed())return;
            if(row==null){Toast.makeText(this,"记录已不存在",Toast.LENGTH_SHORT).show();showList();}else showDetail(row,historicDate);
        });}catch(RuntimeException e){runOnUiThread(()->{if(ticket==generation)Toast.makeText(this,"无法读取记录",Toast.LENGTH_SHORT).show();});}});
    }
    private void showDetail(DateRecords.Row row,LocalDate historicDate){
        detail=row;Instant now=Instant.now();LocalDate due=historicDate!=null?historicDate:DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,ZoneId.systemDefault());
        detailOccurrence=new Occurrence(row,due);detailIsPast=DateMath.completed(due,row.timeMinute,now,ZoneId.systemDefault());begin(DETAIL,"时间详情",this::showList);
        toolbar("ellipsis","编辑或删除",()->new GlassMenu(this,bar.getChildAt(bar.getChildCount()-1),body)
                .item("pen-tool","编辑记录",()->edit(row)).item("trash-2","删除记录",()->confirmDelete(row)).show());
        TextView name=Ui.label(this,row.name,27,true);name.setAccessibilityHeading(true);Ui.add(body,name,11);
        Ui.add(body,small(detailIsPast?"已到期":"按"+DateMath.cycleLabel(row.cycle)+"记录",14),7);
        LinearLayout card=Ui.card(this);Ui.pad(card,20,26,20,25);card.setGravity(Gravity.CENTER);
        TextView intro=small(detailIsPast?"这个时刻已经过去":"距离这个时刻",14);intro.setGravity(Gravity.CENTER);Ui.add(card,intro,0);
        detailCount=new RollingCount(row.timeMinute>=0?30:44,true);detailCount.setValue(distance(detailOccurrence,now,detailIsPast),false);Ui.add(card,detailCount,12);
        TextView date=small(format(due,row.timeMinute),14);date.setGravity(Gravity.CENTER);Ui.add(card,date,8);Ui.add(body,card,23);
        LinearLayout facts=Ui.card(this);fact(facts,"设定时间",format(row.anchor,row.timeMinute));fact(facts,"重复方式",DateMath.cycleLabel(row.cycle));
        if(!row.note.isEmpty())fact(facts,"备注",row.note);Ui.add(body,facts,15);
        if(row.cycle!=DateMath.ONCE){TextView hint=small("重复时间根据最初设定推算，历史展示已到期的每一次。",12);hint.setLineSpacing(d(3),1);Ui.add(body,hint,10);}
        Ui.add(body,Ui.button(this,"加入系统日历",true,()->calendar(row,due)),20);
        TextView help=small("请在系统日历中设置提醒并保存。修改墨记记录后，日历事件不会自动更新。",12);help.setLineSpacing(d(3),1);Ui.add(body,help,10);
    }
    private void fact(LinearLayout card,String label,String value){
        if(card.getChildCount()>0){View line=new View(this);line.setBackgroundColor(Ui.line(this));Ui.add(card,line,11);line.setLayoutParams(new LinearLayout.LayoutParams(-1,1));}
        LinearLayout row=Ui.row(this);Ui.pad(row,0,11,0,0);TextView name=small(label,14);row.addView(name,lp(72,-2));
        TextView text=Ui.label(this,value,14,false);text.setGravity(Gravity.RIGHT);row.addView(text,weight());card.addView(row);
    }
    private void calendar(DateRecords.Row row,LocalDate due){
        boolean allDay=row.timeMinute<0;long start=allDay?due.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli():DateMath.at(due,row.timeMinute,ZoneId.systemDefault()).toEpochMilli();
        Intent i=new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI);
        i.putExtra(CalendarContract.Events.TITLE,"时间记录 · "+row.name);i.putExtra(CalendarContract.Events.DESCRIPTION,"由墨记添加。日期修改后，请手动更新此日历事件。");
        i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start);i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+(allDay?86_400_000L:30*60*1000L));i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,allDay);
        try{startActivity(i);}catch(ActivityNotFoundException missing){Toast.makeText(this,"未找到支持添加事件的日历应用",Toast.LENGTH_LONG).show();}
    }
    private void edit(DateRecords.Row row){showEdit(row.id,row.revision,row.anchor,row.timeMinute,row.cycle,row.name,row.note,row.icon,row.imageUri);}
    private void showEdit(long id,String revision,LocalDate date,int minute,int cycle,String name,String note,String icon,String image){
        editingId=id;editingRevision=revision;editingDate=date;editingCycle=cycle;originalDate=date;originalTime=minute;originalCycle=cycle;originalName=name;originalNote=note;
        editingIcon=TimeVisuals.validIcon(icon)?icon:"clock";originalIcon=editingIcon;editingImage=image==null?"":image;originalImage=editingImage;
        begin(EDIT,id==0?"添加时间记录":"编辑时间记录",this::leaveEditor);
        TextView title=Ui.label(this,"给这个时刻一个名字",25,true);title.setAccessibilityHeading(true);Ui.add(body,title,8);Ui.add(body,small("日期、时间和重复方式都可以自己选择。",14),8);
        section("名称");nameField=Ui.field(this,"例如：会员到期、旅行出发");nameField.setText(name);nameField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        nameField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);Ui.add(body,nameField,8);
        section("图标与图片 · 可选");visualGroup=Ui.column(this);Ui.add(body,visualGroup,8);paintVisuals();
        section("目标日期");dateField=Ui.label(this,DATE.format(editingDate),16,true);Ui.pad(dateField,15,14,15,14);Ui.interactive(dateField,Ui.raised(this),14);
        dateField.setMinimumHeight(d(52));dateField.setOnClickListener(v->pickDate());Ui.add(body,dateField,8);
        LinearLayout precise=Ui.row(this);TextView preciseLabel=Ui.label(this,"指定具体时间",15,true);precise.addView(preciseLabel,weight());
        exactTime=new Switch(this);exactTime.setContentDescription("指定具体时间");exactTime.setThumbTintList(ColorStateList.valueOf(Ui.fg(this)));
        exactTime.setTrackTintList(ColorStateList.valueOf(Ui.mutedColor(this)));precise.addView(exactTime);Ui.add(body,precise,20);
        TextView timeHint=small("关闭时按全天计算，到次日进入历史。",12);Ui.add(body,timeHint,5);
        timeInputs=Ui.row(this);TextView at=small("24 小时制",13);timeInputs.addView(at,weight());
        hourField=timeInput("时",minute>=0?minute/60:9);minuteField=timeInput("分",minute>=0?minute%60:0);
        timeInputs.addView(hourField,lp(72,48));TextView colon=Ui.label(this," : ",18,true);colon.setGravity(Gravity.CENTER);timeInputs.addView(colon);timeInputs.addView(minuteField,lp(72,48));Ui.add(body,timeInputs,10);
        exactTime.setOnCheckedChangeListener((button,checked)->timeInputs.setVisibility(checked?View.VISIBLE:View.GONE));exactTime.setChecked(minute>=0);timeInputs.setVisibility(minute>=0?View.VISIBLE:View.GONE);
        section("重复方式");cycleGroup=Ui.row(this);cycleGroup.setBackground(Ui.shape(this,Ui.raised(this),16));Ui.pad(cycleGroup,4,4,4,4);Ui.add(body,cycleGroup,8);paintCycle();
        TextView hint=small("重复时间按最初设定推算，已到期的每一次会出现在历史中。",12);hint.setLineSpacing(d(2),1);Ui.add(body,hint,8);
        section("备注 · 可选");noteField=Ui.field(this,"写下想记住的内容");noteField.setSingleLine(false);noteField.setGravity(Gravity.TOP|Gravity.LEFT);
        noteField.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);noteField.setMinHeight(d(82));noteField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});noteField.setText(note);Ui.add(body,noteField,8);
        Ui.add(body,Ui.button(this,"保存时间记录",true,this::save),22);
    }
    private EditText timeInput(String hint,int value){
        EditText field=Ui.field(this,hint);field.setInputType(InputType.TYPE_CLASS_NUMBER);field.setGravity(Gravity.CENTER);field.setText(String.format(Locale.ROOT,"%02d",value));
        field.setContentDescription(hint.equals("时")?"小时，0 到 23":"分钟，0 到 59");field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});return field;
    }
    private void paintVisuals(){
        if(visualGroup==null)return;int scrollX=visualScroll==null?0:visualScroll.getScrollX();visualGroup.removeAllViews();LinearLayout card=Ui.card(this);Ui.pad(card,13,13,13,12);
        LinearLayout top=Ui.row(this);top.addView(TimeVisuals.badge(this,editingIcon,editingImage,44),lp(44,44));
        LinearLayout words=Ui.column(this);Ui.pad(words,11,0,6,0);words.addView(Ui.label(this,editingImage.isEmpty()?"选择一个图标":"已选择图片",14,true));
        Ui.add(words,small(editingImage.isEmpty()?"也可以用自己的照片":"原图保留在你选择的位置",11),3);top.addView(words,weight());
        TextView imageButton=Ui.label(this,editingImage.isEmpty()?"选图片":"移除",13,true);imageButton.setGravity(Gravity.CENTER);Ui.pad(imageButton,10,0,10,0);imageButton.setMinHeight(d(40));
        Ui.interactive(imageButton,Ui.raised(this),14);imageButton.setOnClickListener(v->{if(editingImage.isEmpty())chooseImage();else{editingImage="";paintVisuals();}});top.addView(imageButton);card.addView(top);
        HorizontalScrollView scroll=new HorizontalScrollView(this);visualScroll=scroll;scroll.setHorizontalScrollBarEnabled(false);LinearLayout icons=Ui.row(this);scroll.addView(icons);
        int tileSize=Math.min(54,Math.max(44,(getResources().getConfiguration().screenWidthDp-92)/6));
        for(int i=0;i<TimeVisuals.ICONS.length;i++){
            String choice=TimeVisuals.ICONS[i];boolean selected=editingImage.isEmpty()&&choice.equals(editingIcon);
            FrameLayout icon=new FrameLayout(this);icon.setContentDescription(TimeVisuals.LABELS[i]+(selected?"，已选择":""));icon.setSelected(selected);
            icon.setBackground(selected?Ui.outline(this,Ui.raised(this),14,Ui.fg(this)):Ui.shape(this,Ui.raised(this),14));Ui.pad(icon,2,2,2,2);
            icon.addView(TimeVisuals.badge(this,choice,"",tileSize-4),new FrameLayout.LayoutParams(-1,-1));
            icon.setFocusable(true);icon.setOnClickListener(v->{editingIcon=choice;editingImage="";paintVisuals();});
            LinearLayout tile=Ui.column(this);tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.addView(icon,lp(tileSize,tileSize));
            TextView label=small(TimeVisuals.LABELS[i].replace("插画",""),10);label.setGravity(Gravity.CENTER);label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);Ui.add(tile,label,4);
            LinearLayout.LayoutParams item=lp(tileSize,-2);if(i>0)item.leftMargin=d(6);icons.addView(tile,item);
        }
        Ui.add(card,scroll,12);Ui.add(visualGroup,card,0);scroll.post(()->scroll.scrollTo(scrollX,0));
    }
    private void chooseImage(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,302);}catch(ActivityNotFoundException missing){Toast.makeText(this,"未找到图片选择器",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==302&&result==RESULT_OK&&page==EDIT&&data!=null){Uri uri=data.getData();
            if(uri!=null&&"content".equals(uri.getScheme())){editingImage=uri.toString();paintVisuals();}}
    }
    private int readTime(){
        if(exactTime==null||!exactTime.isChecked())return -1;
        try{int hour=Integer.parseInt(hourField.getText().toString()),minute=Integer.parseInt(minuteField.getText().toString());return hour>=0&&hour<24&&minute>=0&&minute<60?hour*60+minute:-2;}catch(NumberFormatException invalid){return -2;}
    }
    private void section(String title){TextView label=Ui.label(this,title,14,true);label.setAccessibilityHeading(true);Ui.add(body,label,21);}
    private void paintCycle(){
        cycleGroup.removeAllViews();for(int i=0;i<3;i++){
            final int choice=i;boolean selected=choice==editingCycle;TextView tab=Ui.label(this,DateMath.cycleLabel(i),14,selected);tab.setGravity(Gravity.CENTER);tab.setMinimumHeight(d(42));
            tab.setTextColor(selected?Ui.fg(this):Ui.mutedColor(this));tab.setSelected(selected);tab.setContentDescription(DateMath.cycleLabel(i)+(selected?"，已选择":""));Ui.interactive(tab,selected?Ui.surface(this):Color.TRANSPARENT,12);
            tab.setOnClickListener(v->{editingCycle=choice;paintCycle();});cycleGroup.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    private void pickDate(){GlassCalendar.show(this,body,editingDate,LocalDate.of(1900,1,1),LocalDate.of(2100,12,31),value->{editingDate=value;if(dateField!=null)dateField.setText(DATE.format(value));});}
    private void save(){
        if(busy)return;String name=nameField.getText().toString().trim(),note=noteField.getText().toString();
        if(name.isEmpty()){nameField.setError("请填写名称");nameField.requestFocus();return;}int minute=readTime();
        if(minute==-2){Toast.makeText(this,"请输入有效时间：小时 0–23，分钟 0–59",Toast.LENGTH_LONG).show();hourField.requestFocus();return;}
        long id=editingId;String revision=editingRevision;LocalDate date=editingDate;int cycle=editingCycle;String icon=editingIcon,image=editingImage,oldImage=originalImage;
        try{if(!image.isEmpty()&&!image.equals(oldImage))TimeVisuals.persist(this,image);}catch(SecurityException denied){Toast.makeText(this,"无法长期访问该图片，请从文件中重新选择",Toast.LENGTH_LONG).show();return;}
        busy=true;
        io.execute(()->{try{long saved=DateRecords.get(this).save(id,revision,name,date,minute,cycle,note,icon,image);DateRecords.Row row=DateRecords.get(this).find(saved);
            if(!oldImage.equals(image))TimeVisuals.releaseIfUnused(this,oldImage);
            runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing()||page!=EDIT)return;hideKeyboard();if(row!=null)showDetail(row,null);else showList();});
        }catch(RuntimeException e){if(!oldImage.equals(image))TimeVisuals.releaseIfUnused(this,image);runOnUiThread(()->{busy=false;if(!isDestroyed()&&page==EDIT)Toast.makeText(this,e.getMessage()==null?"保存失败":e.getMessage(),Toast.LENGTH_LONG).show();});}});
    }
    private void confirmDelete(DateRecords.Row row){
        GlassDialogs.show(GlassDialogs.builder(this).setTitle("删除这个时间记录？").setMessage(row.cycle==DateMath.ONCE?"已添加到系统日历的事件不会被删除。":"将删除这条重复记录及其历史；系统日历中的事件不会被删除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->{
                if(busy)return;busy=true;io.execute(()->{boolean deleted=false;try{deleted=DateRecords.get(this).remove(row.id,row.revision);if(deleted)TimeVisuals.releaseIfUnused(this,row.imageUri);}catch(RuntimeException ignored){}
                    boolean ok=deleted;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;if(ok)showList();else Toast.makeText(this,"记录已变更或删除失败",Toast.LENGTH_SHORT).show();});});
            }));
    }
    private void hideKeyboard(){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null&&nameField!=null)ime.hideSoftInputFromWindow(nameField.getWindowToken(),0);}
    private void leaveEditor(){
        if(busy)return;boolean changed=!nameField.getText().toString().equals(originalName)||!noteField.getText().toString().equals(originalNote)
                ||!editingDate.equals(originalDate)||readTime()!=originalTime||editingCycle!=originalCycle||!editingIcon.equals(originalIcon)||!editingImage.equals(originalImage);
        if(changed){GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->exitEditor()));}else exitEditor();
    }
    private void exitEditor(){hideKeyboard();if(editingId==0)showList();else loadDetail(editingId,detailIsPast&&detailOccurrence!=null?detailOccurrence.date:null);}
    @Override public void onBackPressed(){if(GlassCalendar.dismiss(this)||GlassMenu.dismiss(this))return;if(page==EDIT)leaveEditor();else if(page==DETAIL)showList();else super.onBackPressed();}
}
