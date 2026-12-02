package app.moji.vault;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Date-only picker with month and year navigation and a same-window glass backdrop. */
final class GlassCalendar {
    private static final int DAYS=0,MONTHS=1,YEARS=2;
    private static final String OVERLAY_TAG="app.moji.vault.glass-calendar";
    private static final DateTimeFormatter FULL=DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");
    private final Activity activity;
    private final LocalDate min,max;
    private final Consumer<LocalDate> onSelected;
    private final View safeSource;
    private LocalDate selected;
    private YearMonth shown;
    private int mode=DAYS,yearStart;
    private Modal overlay;
    private LinearLayout grid;
    private TextView selectedLabel,yearButton,monthButton;
    private ToolIcon previous,next;

    static void show(Activity activity,View safeSource,LocalDate selected,LocalDate min,LocalDate max,Consumer<LocalDate> onSelected){
        if(activity.isFinishing()||activity.isDestroyed())return;
        new GlassCalendar(activity,safeSource,selected,min,max,onSelected).show();
    }
    static boolean dismiss(Activity activity){
        View view=activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG);
        if(view instanceof Modal){((Modal)view).close();return true;}return false;
    }
    private GlassCalendar(Activity activity,View safeSource,LocalDate selected,LocalDate min,LocalDate max,Consumer<LocalDate> onSelected){
        if(min.isAfter(max))throw new IllegalArgumentException("日期范围无效");
        this.activity=activity;this.safeSource=safeSource;this.min=min;this.max=max;this.onSelected=onSelected;
        this.selected=clamp(selected);this.shown=YearMonth.from(this.selected);
    }
    private int d(int value){return Ui.dp(activity,value);}
    private LinearLayout.LayoutParams lp(int width,int height){return new LinearLayout.LayoutParams(width<0?width:d(width),height<0?height:d(height));}
    private LocalDate clamp(LocalDate value){return value.isBefore(min)?min:value.isAfter(max)?max:value;}
    private void show(){
        View root=activity.getWindow().getDecorView().findViewById(android.R.id.content);
        if(!(root instanceof FrameLayout))return;
        FrameLayout host=(FrameLayout)root;dismiss(activity);overlay=new Modal(activity,host);overlay.setTag(OVERLAY_TAG);
        host.addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.suppressSiblings();
        int maxHeight=Math.max(d(96),host.getHeight()-d(64));
        ScrollView scroll=new ScrollView(activity){
            @Override protected void onMeasure(int width,int height){
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(maxHeight,MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content=Ui.column(activity);Ui.pad(content,16,14,16,15);scroll.addView(content);

        LinearLayout top=Ui.row(activity);
        TextView title=Ui.label(activity,"选择日期",16,true);title.setAccessibilityHeading(true);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        ToolIcon close=control("close","关闭日期选择",overlay::close);top.addView(close,lp(40,40));content.addView(top);
        selectedLabel=Ui.label(activity,"",23,true);Ui.add(content,selectedLabel,6);

        LinearLayout navigation=Ui.row(activity);Ui.add(content,navigation,14);
        previous=control("back","上一个月",()->move(-1));navigation.addView(previous,lp(40,40));
        LinearLayout labels=Ui.row(activity);labels.setGravity(Gravity.CENTER);
        yearButton=tab("选择年份",()->{mode=mode==YEARS?DAYS:YEARS;yearStart=Math.floorDiv(shown.getYear(),12)*12;render();});labels.addView(yearButton);
        monthButton=tab("选择月份",()->{mode=mode==MONTHS?DAYS:MONTHS;render();});labels.addView(monthButton);
        navigation.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        next=control("arrow","下一个月",()->move(1));navigation.addView(next,lp(40,40));
        grid=Ui.column(activity);Ui.add(content,grid,8);

        LinearLayout actions=Ui.row(activity);Ui.add(content,actions,14);
        TextView today=action("今天",false,()->{selected=clamp(LocalDate.now());shown=YearMonth.from(selected);mode=DAYS;render();});actions.addView(today,new LinearLayout.LayoutParams(0,d(44),1));
        TextView cancel=action("取消",false,overlay::close);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,d(44),1);cp.leftMargin=d(6);actions.addView(cancel,cp);
        TextView confirm=action("确定",true,()->{LocalDate value=selected;overlay.close();onSelected.accept(value);});LinearLayout.LayoutParams ok=new LinearLayout.LayoutParams(0,d(44),1);ok.leftMargin=d(6);actions.addView(confirm,ok);

        FrameLayout panel=new FrameLayout(activity);panel.setClickable(true);panel.setClipToOutline(true);panel.setElevation(d(18));
        if(safeSource==null)panel.setBackground(Glass.opaqueSurface(activity,Ui.surface(activity),26));
        else Glass.floating(panel,safeSource,Ui.surface(activity),26,true);
        panel.addView(scroll,new FrameLayout.LayoutParams(-1,-2));
        int width=Math.max(1,Math.min(d(374),host.getWidth()-d(24)));
        overlay.addView(panel,new FrameLayout.LayoutParams(width,-2,Gravity.CENTER));
        render();overlay.requestFocus();
    }
    private static final class Modal extends FrameLayout {
        private final FrameLayout host;
        private final View previousFocus;
        private final List<View> siblings=new ArrayList<>();
        private final List<Integer> importance=new ArrayList<>();
        private boolean closed;
        Modal(Activity activity,FrameLayout host){
            super(activity);this.host=host;this.previousFocus=host.findFocus();setBackgroundColor(Color.luminance(Ui.bg(activity))>.42f?0x44000000:0x66000000);
            setClickable(true);setFocusableInTouchMode(true);setContentDescription("关闭日期选择");setAccessibilityPaneTitle("选择日期");
            setOnClickListener(v->close());
        }
        void suppressSiblings(){
            for(int i=0;i<host.getChildCount();i++){
                View sibling=host.getChildAt(i);if(sibling==this)continue;
                siblings.add(sibling);importance.add(sibling.getImportantForAccessibility());
                sibling.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
        }
        @Override public boolean dispatchKeyEvent(KeyEvent event){
            if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){if(event.getAction()==KeyEvent.ACTION_UP)close();return true;}
            return super.dispatchKeyEvent(event);
        }
        void close(){
            if(closed)return;closed=true;
            for(int i=0;i<siblings.size();i++)siblings.get(i).setImportantForAccessibility(importance.get(i));
            ViewParent parent=getParent();if(parent instanceof ViewGroup)((ViewGroup)parent).removeView(this);
            if(previousFocus!=null&&previousFocus.isAttachedToWindow())previousFocus.requestFocus();
        }
    }
    private ToolIcon control(String icon,String description,Runnable action){
        ToolIcon view=new ToolIcon(activity,icon,Ui.fg(activity),18);view.setContentDescription(description);
        Ui.interactive(view,Ui.raised(activity),22);view.setOnClickListener(v->action.run());return view;
    }
    private TextView tab(String description,Runnable action){
        TextView view=Ui.label(activity,"",16,true);view.setGravity(Gravity.CENTER);view.setContentDescription(description);
        Ui.pad(view,8,6,8,6);view.setMinHeight(d(40));Ui.interactive(view,Color.TRANSPARENT,13);view.setOnClickListener(v->action.run());return view;
    }
    private TextView action(String text,boolean primary,Runnable action){
        TextView view=Ui.label(activity,text,14,true);view.setGravity(Gravity.CENTER);
        view.setTextColor(primary?Ui.onAction(activity):Ui.fg(activity));Ui.interactive(view,primary?Ui.action(activity):Ui.raised(activity),15);
        view.setOnClickListener(v->action.run());return view;
    }
    private void move(int direction){
        if(mode==DAYS){
            YearMonth target=shown.plusMonths(direction);
            if(target.compareTo(YearMonth.from(min))>=0&&target.compareTo(YearMonth.from(max))<=0)shown=target;
        }else if(mode==MONTHS){
            int year=shown.getYear()+direction;if(year>=min.getYear()&&year<=max.getYear())shown=YearMonth.of(year,shown.getMonthValue());
        }else{
            int target=yearStart+direction*12;
            int first=Math.floorDiv(min.getYear(),12)*12,last=Math.floorDiv(max.getYear(),12)*12;
            if(target>=first&&target<=last)yearStart=target;
        }
        render();
    }
    private void selectMonth(YearMonth month){
        int day=Math.min(selected.getDayOfMonth(),month.lengthOfMonth());
        selected=clamp(month.atDay(day));shown=YearMonth.from(selected);mode=DAYS;render();
    }
    private void render(){
        selectedLabel.setText(FULL.format(selected));
        yearButton.setText(mode==YEARS?Math.max(min.getYear(),yearStart)+"–"+Math.min(max.getYear(),yearStart+11):shown.getYear()+" 年");
        monthButton.setText(mode==YEARS?"":" "+shown.getMonthValue()+" 月");monthButton.setVisibility(mode==YEARS?View.GONE:View.VISIBLE);
        previous.setContentDescription(mode==DAYS?"上一个月":mode==MONTHS?"上一年":"前十二年");
        next.setContentDescription(mode==DAYS?"下一个月":mode==MONTHS?"下一年":"后十二年");
        boolean canPrevious=mode==DAYS?shown.compareTo(YearMonth.from(min))>0:mode==MONTHS?shown.getYear()>min.getYear():yearStart>Math.floorDiv(min.getYear(),12)*12;
        boolean canNext=mode==DAYS?shown.compareTo(YearMonth.from(max))<0:mode==MONTHS?shown.getYear()<max.getYear():yearStart<Math.floorDiv(max.getYear(),12)*12;
        previous.setEnabled(canPrevious);previous.setAlpha(canPrevious?1f:.35f);next.setEnabled(canNext);next.setAlpha(canNext?1f:.35f);
        grid.removeAllViews();if(mode==DAYS)days();else if(mode==MONTHS)months();else years();
    }
    private void days(){
        LinearLayout week=Ui.row(activity);String[] labels={"一","二","三","四","五","六","日"};
        for(String label:labels){TextView v=Ui.label(activity,label,12,false);v.setTextColor(Ui.mutedColor(activity));v.setGravity(Gravity.CENTER);week.addView(v,new LinearLayout.LayoutParams(0,d(30),1));}
        grid.addView(week);
        LocalDate first=shown.atDay(1);int offset=first.getDayOfWeek().getValue()-1;
        int rows=(offset+shown.lengthOfMonth()+6)/7;
        for(int row=0;row<rows;row++){
            LinearLayout line=Ui.row(activity);line.setBaselineAligned(false);
            for(int column=0;column<7;column++){
                int day=row*7+column-offset+1;
                if(day<1||day>shown.lengthOfMonth()){line.addView(new View(activity),new LinearLayout.LayoutParams(0,d(42),1));continue;}
                LocalDate value=shown.atDay(day);boolean allowed=!value.isBefore(min)&&!value.isAfter(max);
                TextView cell=cell(Integer.toString(day),value.equals(selected),allowed,()->{selected=value;render();});
                cell.setContentDescription(FULL.format(value)+(value.equals(selected)?"，已选择":""));line.addView(cell,new LinearLayout.LayoutParams(0,d(42),1));
            }
            grid.addView(line);
        }
    }
    private void months(){
        for(int row=0;row<4;row++){
            LinearLayout line=Ui.row(activity);
            for(int column=0;column<3;column++){
                int month=row*3+column+1;YearMonth value=YearMonth.of(shown.getYear(),month);
                boolean allowed=value.compareTo(YearMonth.from(min))>=0&&value.compareTo(YearMonth.from(max))<=0;
                TextView cell=cell(month+" 月",value.equals(YearMonth.from(selected)),allowed,()->selectMonth(value));
                line.addView(cell,new LinearLayout.LayoutParams(0,d(48),1));
            }grid.addView(line);
        }
    }
    private void years(){
        for(int row=0;row<4;row++){
            LinearLayout line=Ui.row(activity);
            for(int column=0;column<3;column++){
                int year=yearStart+row*3+column;boolean allowed=year>=min.getYear()&&year<=max.getYear();
                TextView cell=cell(Integer.toString(year),year==selected.getYear(),allowed,()->selectMonth(YearMonth.of(year,shown.getMonthValue())));
                line.addView(cell,new LinearLayout.LayoutParams(0,d(48),1));
            }grid.addView(line);
        }
    }
    private TextView cell(String text,boolean selected,boolean enabled,Runnable action){
        TextView view=Ui.label(activity,text,15,selected);view.setGravity(Gravity.CENTER);view.setSelected(selected);view.setEnabled(enabled);
        view.setTextColor(!enabled?Ui.mutedColor(activity):selected?Ui.onAction(activity):Ui.fg(activity));
        if(!enabled)view.setAlpha(.4f);Ui.interactive(view,selected?Ui.action(activity):Color.TRANSPARENT,20);
        view.setOnClickListener(v->action.run());return view;
    }
}
