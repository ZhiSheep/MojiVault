package app.moji.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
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
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Date-only countdowns and a user-controlled handoff to the system calendar. */
public final class TimeActivity extends Activity {
    private static final int LIST=0, DETAIL=1, EDIT=2;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日");
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler dateHandler=new Handler(Looper.getMainLooper());
    private final Runnable dateChanged=()->{
        if(this.page==LIST)loadList();else if(this.page==DETAIL&&this.detail!=null)loadDetail(this.detail.id);
        scheduleDateRefresh();
    };
    private int page=LIST,generation;
    private long editingId;
    private String editingRevision="";
    private LocalDate editingDate;
    private int editingCycle;
    private String originalName="",originalNote="";
    private LocalDate originalDate;
    private int originalCycle;
    private EditText nameField,noteField;
    private TextView dateField;
    private LinearLayout body,bar,cycleGroup;
    private DateRecords.Row detail;
    private boolean busy;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state!=null&&state.getInt("page")==EDIT){
            LocalDate day;
            try{day=LocalDate.parse(state.getString("date"));}catch(Exception invalid){day=LocalDate.now().plusDays(30);}
            showEdit(state.getLong("id"),state.getString("revision",""),day,state.getInt("cycle"),
                    state.getString("name",""),state.getString("note",""));
            originalName=state.getString("originalName",originalName);originalNote=state.getString("originalNote",originalNote);
            try{originalDate=LocalDate.parse(state.getString("originalDate"));}catch(Exception ignored){}
            originalCycle=state.getInt("originalCycle",originalCycle);
        }else if(state!=null&&state.getInt("page")==DETAIL&&state.getLong("id")!=0){
            loadDetail(state.getLong("id"));
        }else if("add".equals(getIntent().getStringExtra("startAction"))){
            showEdit(0,"",LocalDate.now().plusDays(30),DateMath.ONCE,"","");
        }else showList();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("page",page);
        if(page==EDIT&&nameField!=null){
            out.putLong("id",editingId);out.putString("revision",editingRevision);out.putString("date",editingDate.toString());
            out.putInt("cycle",editingCycle);out.putString("name",nameField.getText().toString());out.putString("note",noteField.getText().toString());
            out.putString("originalName",originalName);out.putString("originalNote",originalNote);out.putString("originalDate",originalDate.toString());out.putInt("originalCycle",originalCycle);
        }else if(page==DETAIL&&detail!=null)out.putLong("id",detail.id);
    }
    @Override protected void onResume(){
        super.onResume();if(page==LIST&&body!=null)loadList();else if(page==DETAIL&&detail!=null)loadDetail(detail.id);scheduleDateRefresh();
    }
    @Override protected void onPause(){dateHandler.removeCallbacks(dateChanged);super.onPause();}
    @Override protected void onDestroy(){generation++;dateHandler.removeCallbacks(dateChanged);io.shutdownNow();super.onDestroy();}
    private void scheduleDateRefresh(){
        dateHandler.removeCallbacks(dateChanged);long next=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        dateHandler.postDelayed(dateChanged,Math.max(1000,next-System.currentTimeMillis()+250));
    }

    private int d(int value){return Ui.dp(this,value);}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:d(w),h<0?h:d(h));}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView small(String value,int size){TextView v=Ui.label(this,value,size,false);v.setTextColor(Ui.mutedColor(this));return v;}
    private ToolIcon icon(String name,int color,int size){return new ToolIcon(this,name,color,size);}
    private void begin(int next,String title,Runnable back){
        generation++;page=next;nameField=null;noteField=null;dateField=null;cycleGroup=null;
        LinearLayout root=Ui.column(this);bar=Ui.row(this);Ui.pad(bar,11,4,14,4);bar.setMinimumHeight(d(60));
        ToolIcon previous=icon("back",Ui.fg(this),20);previous.setContentDescription("返回");
        previous.setBackground(Glass.control(this,Ui.surface(this),24));previous.setFocusable(true);previous.setOnClickListener(v->back.run());
        bar.addView(previous,lp(44,44));TextView label=Ui.label(this,title,19,true);Ui.pad(label,12,0,0,0);
        label.setAccessibilityHeading(true);bar.addView(label,weight());root.addView(bar);
        body=Ui.contentScroll(this,root);Ui.pad(body,18,14,18,32);Ui.window(this,root);
    }
    private void toolbar(String name,String description,Runnable action){
        ToolIcon button=icon(name,Ui.fg(this),20);button.setContentDescription(description);button.setFocusable(true);
        button.setBackground(Glass.control(this,Ui.surface(this),24));button.setOnClickListener(v->action.run());bar.addView(button,lp(44,44));
    }
    private void showList(){
        detail=null;begin(LIST,"时间记录",this::finish);toolbar("plus","添加日期",this::add);loadList();
    }
    private void add(){showEdit(0,"",LocalDate.now().plusDays(30),DateMath.ONCE,"","");}
    private void loadList(){
        if(io.isShutdown())return;
        int ticket=++generation;LocalDate today=LocalDate.now();
        io.execute(()->{
            try{
                List<DateRecords.Row> rows=DateRecords.get(this).all(today);
                runOnUiThread(()->{if(ticket==generation&&page==LIST&&!isFinishing()&&!isDestroyed())renderList(rows,today);});
            }catch(RuntimeException e){runOnUiThread(()->{if(ticket==generation&&page==LIST){body.removeAllViews();Ui.add(body,Ui.muted(this,"日期记录暂时无法读取"),10);}});}
        });
    }
    private void renderList(List<DateRecords.Row> rows,LocalDate today){
        body.removeAllViews();TextView h=Ui.label(this,"重要日期",28,true);h.setAccessibilityHeading(true);Ui.add(body,h,4);
        Ui.add(body,small(rows.isEmpty()?"从一个日期开始。":"按日期远近排列。",14),7);
        if(rows.isEmpty()){
            LinearLayout empty=Ui.card(this);Ui.pad(empty,21,23,21,21);
            ToolIcon mark=icon("clock",Ui.accent(this),25);mark.setBackground(Ui.shape(this,Ui.tint(this),18));empty.addView(mark,lp(52,52));
            Ui.add(empty,Ui.label(this,"从一个日期开始",20,true),18);
            TextView explain=small("纪念日、到期日，或是你期待的某一天。",14);explain.setLineSpacing(d(3),1);Ui.add(empty,explain,8);
            Ui.add(empty,Ui.button(this,"添加日期",true,this::add),21);Ui.add(body,empty,22);
        }else{
            DateRecords.Row first=rows.get(0);Ui.add(body,hero(first,today),20);
            if(rows.size()>1){
                TextView title=Ui.label(this,"更多日期",17,true);title.setAccessibilityHeading(true);Ui.add(body,title,24);
                LinearLayout list=Ui.column(this);list.setBackground(Ui.shape(this,Ui.surface(this),22));Ui.pad(list,14,1,14,1);
                for(int i=1;i<rows.size();i++)recordRow(list,rows.get(i),today);
                Ui.add(body,list,10);
            }
        }
        TextView privacy=small("日期记录仅保存在本机，密码库备份不包含这些记录。",12);
        privacy.setLineSpacing(d(3),1);Ui.add(body,privacy,21);
    }
    private View hero(DateRecords.Row row,LocalDate today){
        LocalDate due=row.due(today);long days=ChronoUnit.DAYS.between(today,due);
        LinearLayout card=Ui.column(this);Ui.pad(card,20,18,20,19);Ui.interactive(card,Ui.mix(Ui.surface(this),Ui.action(this),.18f),25);
        card.setOnClickListener(v->loadDetail(row.id));
        LinearLayout top=Ui.row(this);ToolIcon clock=icon("clock",Ui.accent(this),17);top.addView(clock,lp(22,22));
        TextView label=small(days<0?"最近经过":"最近的日期",13);Ui.pad(label,6,0,0,0);top.addView(label,weight());
        top.addView(icon("forward",Ui.mutedColor(this),15),lp(20,22));card.addView(top);
        LinearLayout content=Ui.row(this);content.setBaselineAligned(false);
        LinearLayout words=Ui.column(this);Ui.pad(words,0,0,8,0);
        TextView name=Ui.label(this,row.name,19,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        Ui.add(words,small(DATE.format(due)+(row.cycle==DateMath.ONCE?"":" · 推算"),12),6);content.addView(words,weight());
        LinearLayout number=Ui.column(this);number.setGravity(Gravity.RIGHT);
        TextView value=Ui.label(this,Long.toString(Math.abs(days)),45,true);value.setTextColor(Ui.accent(this));number.addView(value);
        TextView caption=small(days<0?"天前":days==0?"就是今天":"天后",12);caption.setGravity(Gravity.RIGHT);number.addView(caption);content.addView(number);
        Ui.add(card,content,21);
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){card.setAlpha(0f);card.setTranslationY(d(6));card.animate().alpha(1f).translationY(0).setDuration(260).start();}
        return card;
    }
    private void recordRow(LinearLayout list,DateRecords.Row row,LocalDate today){
        if(list.getChildCount()>0){View line=new View(this);line.setBackgroundColor(Ui.line(this));list.addView(line,new LinearLayout.LayoutParams(-1,1));}
        LocalDate due=row.due(today);long days=ChronoUnit.DAYS.between(today,due);
        LinearLayout line=Ui.row(this);Ui.pad(line,3,13,1,13);Ui.interactive(line,Color.TRANSPARENT,12);line.setOnClickListener(v->loadDetail(row.id));
        ToolIcon mark=icon("clock",Ui.accent(this),19);mark.setBackground(Ui.shape(this,Ui.raised(this),13));line.addView(mark,lp(40,40));
        LinearLayout words=Ui.column(this);Ui.pad(words,11,0,8,0);TextView name=Ui.label(this,row.name,15,true);
        name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
        Ui.add(words,small(DATE.format(due)+(row.cycle==DateMath.ONCE?"":" · 推算"),12),4);line.addView(words,weight());
        TextView distance=Ui.label(this,days==0?"今天":days>0?days+" 天后":(-days)+" 天前",13,true);
        distance.setTextColor(days<0?Ui.mutedColor(this):Ui.accent(this));line.addView(distance);line.addView(icon("forward",Ui.mutedColor(this),14),lp(19,25));
        list.addView(line);
    }
    private void loadDetail(long id){
        int ticket=++generation;
        io.execute(()->{
            try{DateRecords.Row row=DateRecords.get(this).find(id);runOnUiThread(()->{
                if(ticket!=generation||isFinishing()||isDestroyed())return;
                if(row==null){Toast.makeText(this,"记录已不存在",Toast.LENGTH_SHORT).show();showList();}else showDetail(row);
            });}catch(RuntimeException e){runOnUiThread(()->{if(ticket==generation)Toast.makeText(this,"无法读取记录",Toast.LENGTH_SHORT).show();});}
        });
    }
    private void showDetail(DateRecords.Row row){
        detail=row;begin(DETAIL,"日期详情",this::showList);
        toolbar("ellipsis","编辑或删除",()->{
            PopupMenu menu=new PopupMenu(this,bar.getChildAt(bar.getChildCount()-1),Gravity.END);
            menu.getMenu().add("编辑日期").setOnMenuItemClickListener(item->{edit(row);return true;});
            menu.getMenu().add("删除记录").setOnMenuItemClickListener(item->{confirmDelete(row);return true;});menu.show();
        });
        LocalDate due=row.due(LocalDate.now());long days=ChronoUnit.DAYS.between(LocalDate.now(),due);
        TextView name=Ui.label(this,row.name,27,true);name.setAccessibilityHeading(true);Ui.add(body,name,11);
        Ui.add(body,small(row.cycle==DateMath.ONCE?"日期记录":"按"+DateMath.cycleLabel(row.cycle)+"推算的日期",14),7);
        LinearLayout card=Ui.card(this);Ui.pad(card,20,26,20,25);card.setGravity(Gravity.CENTER);
        TextView intro=small(days<0?"这个日子已经过去":days==0?"这个日子":"距离这个日子还有",14);intro.setGravity(Gravity.CENTER);Ui.add(card,intro,0);
        LinearLayout number=Ui.row(this);number.setGravity(Gravity.CENTER|Gravity.BOTTOM);
        TextView value=Ui.label(this,days==0?"今天":Long.toString(Math.abs(days)),64,true);value.setTextColor(Ui.accent(this));number.addView(value);
        if(days!=0){TextView unit=small("天",16);Ui.pad(unit,7,0,0,9);number.addView(unit);}Ui.add(card,number,12);
        TextView date=small(DATE.format(due),14);date.setGravity(Gravity.CENTER);Ui.add(card,date,8);Ui.add(body,card,23);
        LinearLayout facts=Ui.card(this);fact(facts,"设定日期",DATE.format(row.anchor));fact(facts,"重复方式",DateMath.cycleLabel(row.cycle));
        if(!row.note.isEmpty())fact(facts,"备注",row.note);Ui.add(body,facts,15);
        if(row.cycle!=DateMath.ONCE){TextView hint=small("重复日期是根据设定日期推算的，实际情况请自行确认。",12);hint.setLineSpacing(d(3),1);Ui.add(body,hint,10);}
        Ui.add(body,Ui.button(this,"加入系统日历",true,()->calendar(row)),20);
        TextView help=small("本次日期会交给日历，请在日历中设置提醒"+(row.cycle==DateMath.ONCE?"":"及重复方式")+"并保存。修改墨记中的日期后，日历事件不会自动更新。",12);help.setLineSpacing(d(3),1);Ui.add(body,help,10);
    }
    private void fact(LinearLayout card,String label,String value){
        if(card.getChildCount()>0){View line=new View(this);line.setBackgroundColor(Ui.line(this));Ui.add(card,line,11);line.setLayoutParams(new LinearLayout.LayoutParams(-1,1));}
        LinearLayout row=Ui.row(this);Ui.pad(row,0,11,0,0);TextView name=small(label,14);row.addView(name,lp(72,-2));
        TextView text=Ui.label(this,value,14,false);text.setGravity(Gravity.RIGHT);row.addView(text,weight());card.addView(row);
    }
    private void calendar(DateRecords.Row row){
        LocalDate due=row.due(LocalDate.now());long start=due.atTime(9,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Intent i=new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI);
        i.putExtra(CalendarContract.Events.TITLE,"日期提醒 · "+row.name);
        i.putExtra(CalendarContract.Events.DESCRIPTION,"由墨记添加。日期修改后，请手动更新此日历事件。");
        i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start);i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+30*60*1000L);
        try{startActivity(i);}catch(ActivityNotFoundException missing){Toast.makeText(this,"未找到支持添加事件的日历应用",Toast.LENGTH_LONG).show();}
    }
    private void edit(DateRecords.Row row){showEdit(row.id,row.revision,row.anchor,row.cycle,row.name,row.note);}
    private void showEdit(long id,String revision,LocalDate date,int cycle,String name,String note){
        editingId=id;editingRevision=revision;editingDate=date;editingCycle=cycle;
        originalDate=date;originalCycle=cycle;originalName=name;originalNote=note;
        begin(EDIT,id==0?"添加日期":"编辑日期",this::leaveEditor);
        TextView title=Ui.label(this,"给这个日子一个名字",25,true);title.setAccessibilityHeading(true);Ui.add(body,title,8);
        Ui.add(body,small("可以记录任何对你重要的日期。",14),8);
        section("名称");nameField=Ui.field(this,"例如：会员到期、旅行出发");nameField.setText(name);
        nameField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});nameField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);Ui.add(body,nameField,8);
        section("目标日期");dateField=Ui.label(this,DATE.format(editingDate),16,true);Ui.pad(dateField,15,14,15,14);
        Ui.interactive(dateField,Ui.raised(this),14);dateField.setMinimumHeight(d(52));dateField.setOnClickListener(v->pickDate());Ui.add(body,dateField,8);
        section("重复方式");cycleGroup=Ui.row(this);cycleGroup.setBackground(Ui.shape(this,Ui.raised(this),16));Ui.pad(cycleGroup,4,4,4,4);Ui.add(body,cycleGroup,8);paintCycle();
        TextView hint=small("重复日期按原始日期推算，可随时更改。",12);Ui.add(body,hint,8);
        section("备注 · 可选");noteField=Ui.field(this,"写下想记住的内容");noteField.setSingleLine(false);noteField.setGravity(Gravity.TOP|Gravity.LEFT);
        noteField.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteField.setMinHeight(d(82));noteField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});noteField.setText(note);Ui.add(body,noteField,8);
        Ui.add(body,Ui.button(this,"保存日期",true,this::save),22);
    }
    private void section(String title){TextView label=Ui.label(this,title,14,true);label.setAccessibilityHeading(true);Ui.add(body,label,21);}
    private void paintCycle(){
        cycleGroup.removeAllViews();for(int i=0;i<3;i++){
            final int choice=i;boolean selected=choice==editingCycle;TextView tab=Ui.label(this,DateMath.cycleLabel(i),14,selected);
            tab.setGravity(Gravity.CENTER);tab.setMinimumHeight(d(42));tab.setTextColor(selected?Ui.fg(this):Ui.mutedColor(this));tab.setSelected(selected);
            tab.setContentDescription(DateMath.cycleLabel(i)+(selected?"，已选择":""));Ui.interactive(tab,selected?Ui.surface(this):Color.TRANSPARENT,12);
            tab.setOnClickListener(v->{editingCycle=choice;paintCycle();});cycleGroup.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    private void pickDate(){
        DatePickerDialog dialog=new DatePickerDialog(this,(view,y,m,day)->{editingDate=LocalDate.of(y,m+1,day);dateField.setText(DATE.format(editingDate));},
                editingDate.getYear(),editingDate.getMonthValue()-1,editingDate.getDayOfMonth());
        dialog.getDatePicker().setMinDate(LocalDate.of(1900,1,1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        dialog.getDatePicker().setMaxDate(LocalDate.of(2100,12,31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());dialog.show();
    }
    private void save(){
        if(busy)return;String name=nameField.getText().toString().trim(),note=noteField.getText().toString();
        if(name.isEmpty()){nameField.setError("请填写名称");nameField.requestFocus();return;}
        long id=editingId;String revision=editingRevision;LocalDate date=editingDate;int cycle=editingCycle;busy=true;
        io.execute(()->{
            try{long saved=DateRecords.get(this).save(id,revision,name,date,cycle,note);DateRecords.Row row=DateRecords.get(this).find(saved);
                runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing()||page!=EDIT)return;hideKeyboard();if(row!=null)showDetail(row);else showList();});
            }catch(RuntimeException e){runOnUiThread(()->{busy=false;if(!isDestroyed()&&page==EDIT)Toast.makeText(this,e.getMessage()==null?"保存失败":e.getMessage(),Toast.LENGTH_LONG).show();});}
        });
    }
    private void confirmDelete(DateRecords.Row row){
        new AlertDialog.Builder(this).setTitle("删除这个日期？").setMessage("已添加到系统日历的事件不会被删除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->{
                if(busy)return;busy=true;io.execute(()->{boolean deleted=false;try{deleted=DateRecords.get(this).remove(row.id,row.revision);}catch(RuntimeException ignored){}
                    boolean ok=deleted;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;if(ok)showList();else Toast.makeText(this,"记录已变更或删除失败",Toast.LENGTH_SHORT).show();});});
            }).show();
    }
    private void hideKeyboard(){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null&&nameField!=null)ime.hideSoftInputFromWindow(nameField.getWindowToken(),0);}
    private void leaveEditor(){
        if(busy)return;
        boolean changed=!nameField.getText().toString().equals(originalName)||!noteField.getText().toString().equals(originalNote)
                ||!editingDate.equals(originalDate)||editingCycle!=originalCycle;
        if(changed){new AlertDialog.Builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null)
                .setPositiveButton("放弃",(dialog,which)->exitEditor()).show();}else exitEditor();
    }
    private void exitEditor(){hideKeyboard();if(editingId==0)showList();else loadDetail(editingId);}
    @Override public void onBackPressed(){if(page==EDIT)leaveEditor();else if(page==DETAIL)showList();else super.onBackPressed();}
}
