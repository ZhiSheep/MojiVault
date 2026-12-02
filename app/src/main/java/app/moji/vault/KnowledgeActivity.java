package app.moji.vault;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A local notebook for text and web references; bookmarks stay in the existing store. */
public final class KnowledgeActivity extends Activity {
    static final String EXTRA_EDIT_URL="knowledge.editUrl", EXTRA_OPEN_KIND="knowledge.kind", EXTRA_OPEN_ID="knowledge.id";
    private static final int LIST=0,DETAIL=1,EDIT=2,BATCH=40;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable search=this::refresh;
    private int page=LIST,filter=0,limit=BATCH,generation=0;
    private String query="",folder="",kind="note",revision="";
    private long id;
    private boolean busy,external,readerLaunched;
    private String[] initial;
    private EditText title,url,body,folderField,tags,searchField;
    private LinearLayout root,bar,content,results,filters;
    private TextView error;
    private View save;
    private static final class Item {
        long id,modified;String kind,title,body,folder,tags,revision,url;
        static Item note(NotesStore.Row r){Item i=new Item();i.id=r.id;i.modified=r.modified;i.kind="note";i.title=r.title;i.body=r.body;i.folder=r.folder;i.tags=r.tags;i.revision=r.revision;i.url="";return i;}
        static Item link(Bookmarks.Row r){Item i=new Item();i.id=r.id;i.modified=r.modified;i.kind="web";i.title=r.title;i.body=r.note;i.folder=r.folder;i.tags=r.tags;i.revision=r.revision;i.url=r.url;return i;}
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state!=null){
            query=state.getString("query","");folder=state.getString("folder","");filter=state.getInt("filter");limit=state.getInt("limit",BATCH);external=state.getBoolean("external");
            int restored=state.getInt("page");kind=state.getString("kind","note");id=state.getLong("id");revision=state.getString("revision","");
            if(restored==EDIT&&state.getStringArray("form")!=null){edit(kind,id,revision,state.getStringArray("form"));String[] original=state.getStringArray("initial");if(original!=null)initial=original;return;}
            if(restored==DETAIL&&id!=0){detail(kind,id);return;}
            list();return;
        }
        String link=WebAddress.absolute(getIntent().getStringExtra(EXTRA_EDIT_URL));
        if(link!=null){external=true;loadByUrl(link);return;}
        String openKind=getIntent().getStringExtra(EXTRA_OPEN_KIND);long openId=getIntent().getLongExtra(EXTRA_OPEN_ID,0);
        if(("note".equals(openKind)||"web".equals(openKind))&&openId>0){external=true;detail(openKind,openId);}else list();
    }
    private int dp(int value){return Ui.dp(this,value);}
    private void begin(int mode,String heading,Runnable back){
        main.removeCallbacks(search);generation++;page=mode;results=null;filters=null;
        root=Ui.column(this);bar=Ui.row(this);Ui.pad(bar,14,6,16,6);bar.setMinimumHeight(dp(60));
        ToolIcon arrow=action("back","返回",back);bar.addView(arrow,new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView label=Ui.label(this,heading,22,true);label.setAccessibilityHeading(true);Ui.pad(label,12,0,0,0);bar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);content=Ui.contentScroll(this,root);Ui.window(this,root);content.requestFocus();
    }
    private ToolIcon action(String glyph,String description,Runnable click){
        ToolIcon icon=new ToolIcon(this,glyph,Ui.fg(this),19);icon.setContentDescription(description);icon.setBackground(Glass.control(this,Ui.surface(this),24));icon.setFocusable(true);icon.setOnClickListener(v->click.run());return icon;
    }
    private void list(){
        hideKeyboard();begin(LIST,"知识库",this::finish);
        ToolIcon plus=action("plus","新建",()->{});bar.addView(plus,new LinearLayout.LayoutParams(dp(44),dp(44)));
        plus.setOnClickListener(v->new GlassMenu(this,plus,root).title("添加到知识库")
            .item("pen-tool","写笔记",()->edit("note",0,"",new String[]{"","","",folder,""}))
            .item("globe","保存网页",()->edit("web",0,"",new String[]{"","","",folder,""}))
            .item("arrow","打开网页",()->startActivity(new Intent(this,WebActivity.class).putExtra("startAction","address"))).show());
        TextView intro=Ui.muted(this,"把想法和网页，留在同一个地方。");intro.setTextSize(14);Ui.add(content,intro,2);
        searchField=Ui.field(this,"搜索笔记、网页与标签");searchField.setContentDescription("搜索知识库");searchField.setSingleLine(true);searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);searchField.setText(query);
        Ui.add(content,WebViews.field(this,searchField,R.drawable.web_search,null),17);
        searchField.addTextChangedListener(watch(()->{query=searchField.getText().toString();limit=BATCH;generation++;main.removeCallbacks(search);main.postDelayed(search,180);}));
        searchField.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){hideKeyboard();refresh();return true;}return false;});
        LinearLayout tabs=Ui.row(this);String[] labels={"全部","笔记","网页"};
        for(int i=0;i<labels.length;i++){final int index=i;TextView tab=Ui.label(this,labels[i],14,filter==i);tab.setGravity(Gravity.CENTER);Ui.pad(tab,15,9,15,9);tab.setTextColor(filter==i?Ui.onAction(this):Ui.mutedColor(this));Ui.interactive(tab,filter==i?Ui.action(this):Color.TRANSPARENT,18);tab.setSelected(filter==i);
            tab.setOnClickListener(v->{filter=index;limit=BATCH;list();});tabs.addView(tab);}
        Ui.add(content,tabs,16);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);filters=Ui.row(this);strip.addView(filters);Ui.add(content,strip,8);
        results=Ui.column(this);Ui.add(content,results,8);
        TextView local=Ui.muted(this,"记录仅保存在本机，暂未包含在密码库备份中。");local.setTextSize(12);Ui.add(content,local,24);refresh();
    }
    private TextWatcher watch(Runnable action){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){action.run();}public void afterTextChanged(Editable e){}};}
    private void refresh(){
        if(page!=LIST||results==null||io.isShutdown())return;
        int ticket=++generation,selected=filter,max=limit;String term=query,selectedFolder=folder;
        io.execute(()->{
            try{
                NotesStore notes=NotesStore.get(this);Bookmarks links=Bookmarks.get(this);
                TreeSet<String> names=new TreeSet<>((a,b)->{int order=String.CASE_INSENSITIVE_ORDER.compare(a,b);return order!=0?order:a.compareTo(b);});names.addAll(notes.folders());names.addAll(links.folders());names.remove("");
                String current=names.contains(selectedFolder)?selectedFolder:"";List<Item> items=new ArrayList<>();
                if(selected!=2)for(NotesStore.Row r:notes.rows(term,current,max+1))items.add(Item.note(r));
                if(selected!=1)for(Bookmarks.Row r:links.rows(term,current,max+1))items.add(Item.link(r));
                Collections.sort(items,(a,b)->{int c=Long.compare(b.modified,a.modified);if(c!=0)return c;c=a.kind.compareTo(b.kind);return c!=0?c:Long.compare(b.id,a.id);});
                boolean more=items.size()>max;if(more)items=new ArrayList<>(items.subList(0,max));final List<Item> finalItems=items;
                runOnUiThread(()->{if(ticket!=generation||isDestroyed()||isFinishing()||page!=LIST)return;folder=current;renderFolders(new ArrayList<>(names));renderItems(finalItems,more);});
            }catch(RuntimeException failure){runOnUiThread(()->{if(ticket!=generation||results==null||isDestroyed())return;results.removeAllViews();Ui.add(results,Ui.muted(this,"暂时无法读取知识库"),12);Ui.add(results,Ui.button(this,"重试",false,this::refresh),8);});}
        });
    }
    private void renderFolders(List<String> names){
        filters.removeAllViews();if(names.isEmpty())return;names.add(0,"");
        for(String name:names){boolean selected=name.equals(folder);TextView chip=Ui.label(this,name.isEmpty()?"所有文件夹":name,13,selected);Ui.pad(chip,11,7,11,7);chip.setTextColor(selected?Ui.fg(this):Ui.mutedColor(this));Ui.interactive(chip,selected?Ui.raised(this):Color.TRANSPARENT,16);chip.setOnClickListener(v->{folder=name;limit=BATCH;refresh();});filters.addView(chip);}
    }
    private void renderItems(List<Item> items,boolean more){
        results.removeAllViews();
        if(items.isEmpty()){
            boolean filtered=!query.trim().isEmpty()||!folder.isEmpty()||filter!=0;
            LinearLayout empty=Ui.column(this);Ui.pad(empty,7,30,7,10);
            TextView title=Ui.label(this,filtered?"没有找到记录":"写下第一条记录",19,true);Ui.add(empty,title,0);
            TextView message=Ui.muted(this,filtered?"试试其他关键词或文件夹。":"添加笔记，或把值得回看的网页和想法放在一起。");message.setLineSpacing(dp(3),1f);Ui.add(empty,message,9);
            if(!filtered)Ui.add(empty,Ui.button(this,"写一篇笔记",true,()->edit("note",0,"",new String[]{"","","",folder,""})),20);
            Ui.add(results,empty,0);return;
        }
        TextView heading=Ui.muted(this,"最近更新");heading.setTextSize(13);Ui.add(results,heading,2);
        for(Item item:items){
            LinearLayout card=Ui.column(this);Ui.pad(card,17,15,17,15);Ui.interactive(card,Ui.surface(this),20);card.setFocusable(true);
            LinearLayout top=Ui.row(this);ToolIcon icon=new ToolIcon(this,item.kind.equals("note")?"book-open-text":"globe",Ui.mutedColor(this),17);top.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView meta=Ui.muted(this,(item.kind.equals("note")?"笔记":"网页")+"  ·  "+item.folder);meta.setSingleLine();meta.setEllipsize(TextUtils.TruncateAt.END);Ui.pad(meta,6,0,0,0);top.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
            TextView when=Ui.muted(this,DateFormat.getDateInstance(DateFormat.SHORT).format(item.modified));when.setTextSize(12);top.addView(when);card.addView(top);
            TextView title=Ui.label(this,item.title,18,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);Ui.add(card,title,11);
            String preview=item.body.trim().isEmpty()?(item.kind.equals("web")?item.url:"暂无正文"):item.body.trim();
            TextView desc=Ui.muted(this,preview);desc.setMaxLines(2);desc.setEllipsize(TextUtils.TruncateAt.END);desc.setLineSpacing(dp(2),1f);Ui.add(card,desc,6);
            if(!item.tags.trim().isEmpty()){TextView tag=Ui.muted(this,"# "+item.tags);tag.setTextSize(12);tag.setMaxLines(1);tag.setEllipsize(TextUtils.TruncateAt.END);Ui.add(card,tag,10);}
            card.setContentDescription(item.title+"，"+(item.kind.equals("note")?"笔记":"网页")+"，"+preview);card.setOnClickListener(v->detail(item.kind,item.id));Ui.add(results,card,10);
        }
        if(more)Ui.add(results,Ui.button(this,"显示更多",false,()->{limit+=BATCH;refresh();}),12);
    }
    private void loadByUrl(String link){
        begin(DETAIL,"知识库",this::finish);Ui.add(content,Ui.muted(this,"正在读取…"),12);int ticket=generation;
        io.execute(()->{Bookmarks.Row row=null;try{row=Bookmarks.get(this).forUrl(link);}catch(RuntimeException ignored){}final Bookmarks.Row value=row;runOnUiThread(()->{if(ticket!=generation||isDestroyed())return;if(value==null){Toast.makeText(this,"网页记录不存在",Toast.LENGTH_SHORT).show();finish();}else{Item item=Item.link(value);edit("web",item.id,item.revision,formOf(item));}});});
    }
    private void detail(String itemKind,long itemId){
        kind=itemKind;id=itemId;begin(DETAIL,itemKind.equals("note")?"笔记":"网页记录",this::onBackPressed);Ui.add(content,Ui.muted(this,"正在读取…"),10);int ticket=generation;
        io.execute(()->{Item found=null;try{if(itemKind.equals("note")){NotesStore.Row r=NotesStore.get(this).find(itemId);if(r!=null)found=Item.note(r);}else{Bookmarks.Row r=Bookmarks.get(this).find(itemId);if(r!=null)found=Item.link(r);}}catch(RuntimeException ignored){}final Item item=found;
            runOnUiThread(()->{if(ticket!=generation||isDestroyed())return;if(item==null){Toast.makeText(this,"记录不存在或暂时无法读取",Toast.LENGTH_SHORT).show();if(external)finish();else list();return;}renderDetail(item);});});
    }
    private void renderDetail(Item item){
        content.removeAllViews();revision=item.revision;bar.addView(action("pen-tool","编辑",()->edit(item.kind,item.id,item.revision,formOf(item))),new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView name=Ui.label(this,item.title,29,true);name.setLineSpacing(dp(3),1f);Ui.add(content,name,15);
        String info=item.folder+"  ·  更新于 "+DateFormat.getDateInstance(DateFormat.MEDIUM).format(item.modified);TextView meta=Ui.muted(this,info);Ui.add(content,meta,10);
        if(!item.tags.trim().isEmpty()){TextView tag=Ui.muted(this,"# "+item.tags);Ui.add(content,tag,8);}
        if(item.kind.equals("web")){
            LinearLayout link=Ui.card(this);TextView label=Ui.muted(this,"网页链接");Ui.add(link,label,0);TextView address=Ui.label(this,item.url,14,false);address.setTextIsSelectable(true);Ui.add(link,address,7);
            Ui.add(link,Ui.button(this,"打开网页",true,()->open(item.url)),14);Ui.add(content,link,23);
        }
        if(!item.body.trim().isEmpty()){TextView text=Ui.label(this,item.body,16,false);text.setTextIsSelectable(true);text.setLineSpacing(dp(5),1.05f);Ui.add(content,text,25);}
        else if(item.kind.equals("note"))Ui.add(content,Ui.muted(this,"暂无正文"),25);
    }
    private void open(String link){readerLaunched=true;startActivity(new Intent(this,ReaderActivity.class).putExtra(ReaderActivity.EXTRA_URL,link).putExtra(ReaderActivity.EXTRA_COLOR,Ui.bg(this)).putExtra(ReaderActivity.EXTRA_PALETTE,new int[]{Ui.surface(this),Ui.fg(this),Ui.mutedColor(this),Ui.accent(this)}).putExtra(ReaderActivity.EXTRA_STYLE,Ui.style(this)));}
    private String[] formOf(Item item){return new String[]{item.title,item.url,item.body,item.folder,item.tags};}
    private void edit(String itemKind,long itemId,String rev,String[] values){
        hideKeyboard();kind=itemKind;id=itemId;revision=rev;initial=values.clone();boolean isWeb=itemKind.equals("web");
        begin(EDIT,itemId==0?(isWeb?"保存网页":"新建笔记"):(isWeb?"编辑网页记录":"编辑笔记"),this::onBackPressed);
        save=Ui.button(this,"保存",true,this::save);bar.addView(save);
        title=field("标题",isWeb?"留空时使用网站域名":"给这篇笔记起个名字",values[0],160,false);
        if(isWeb){url=field("网址","https://",values[1],8192,false);url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);}else url=null;
        body=field(isWeb?"笔记":"正文","写下想保留的内容",values[2],isWeb?14000:50000,true);
        folderField=field("文件夹",isWeb?"常用网页":"未分类",values[3],80,false);tags=field("标签","用逗号分隔",values[4],240,false);
        error=Ui.muted(this,"");error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.add(content,error,10);
        if(itemId!=0)Ui.add(content,Ui.button(this,"删除记录",false,()->GlassDialogs.show(GlassDialogs.builder(this).setTitle("删除这条记录？").setMessage("这条记录及其中的笔记将从此设备移除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->persist(true)))),20);
    }
    private EditText field(String name,String hint,String value,int max,boolean multi){
        TextView label=Ui.label(this,name,14,true);Ui.add(content,label,16);EditText input=Ui.field(this,hint);input.setId(View.generateViewId());label.setLabelFor(input.getId());input.setContentDescription(name);input.setSingleLine(!multi);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        if(multi){input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(6);input.setMaxLines(16);input.setGravity(Gravity.TOP|Gravity.START);}input.setText(value);Ui.add(content,input,7);return input;
    }
    private String[] form(){return new String[]{title.getText().toString(),url==null?"":url.getText().toString(),body.getText().toString(),folderField.getText().toString(),tags.getText().toString()};}
    private void save(){if(kind.equals("web")&&WebAddress.input(url.getText().toString())==null){url.setError("请输入有效的网页地址");url.requestFocus();return;}persist(false);}
    private void persist(boolean delete){
        if(busy)return;busy=true;save.setEnabled(false);String[] fields=form();long entry=id;String type=kind,rev=revision;
        io.execute(()->{String failure=null;try{
            if(type.equals("web")){Bookmarks db=Bookmarks.get(this);if(delete){if(!db.remove(entry,rev))throw new IllegalStateException("记录已变更，请重新打开");}else db.save(entry,rev,fields[1],fields[0],fields[3],fields[4],fields[2]);}
            else{NotesStore db=NotesStore.get(this);if(delete){if(!db.remove(entry,rev))throw new IllegalStateException("记录已变更，请重新打开");}else db.save(entry,rev,fields[0],fields[2],fields[3],fields[4]);}
        }catch(IllegalArgumentException|IllegalStateException issue){failure=issue.getMessage();}catch(RuntimeException issue){failure="存储暂不可用，请重试";}final String message=failure;
            runOnUiThread(()->{if(isDestroyed()||isFinishing())return;busy=false;save.setEnabled(true);if(message!=null){error.setText(message);error.setVisibility(View.VISIBLE);return;}
                Toast.makeText(this,delete?"已删除":"已保存",Toast.LENGTH_SHORT).show();if(external&&getIntent().hasExtra(EXTRA_EDIT_URL)){finish();return;}if(!delete&&entry!=0)detail(type,entry);else if(external)finish();else list();});});
    }
    private void leaveEditor(){hideKeyboard();if(external&&getIntent().hasExtra(EXTRA_EDIT_URL))finish();else if(id!=0)detail(kind,id);else list();}
    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this)||busy)return;
        if(page==EDIT){if(!Arrays.equals(initial,form()))GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->leaveEditor()));else leaveEditor();}
        else if(page==DETAIL){hideKeyboard();if(external)finish();else list();}else{hideKeyboard();super.onBackPressed();}
    }
    private void hideKeyboard(){View focus=getCurrentFocus();if(focus!=null){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}}
    @Override protected void onResume(){super.onResume();if(page==LIST&&results!=null)refresh();else if(readerLaunched&&page==DETAIL&&id!=0){readerLaunched=false;detail(kind,id);}}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("query",query);out.putString("folder",folder);out.putInt("filter",filter);out.putInt("limit",limit);out.putInt("page",page);out.putBoolean("external",external);out.putString("kind",kind);out.putLong("id",id);out.putString("revision",revision);if(page==EDIT&&title!=null){out.putStringArray("form",form());out.putStringArray("initial",initial);}}
    @Override protected void onDestroy(){generation++;main.removeCallbacks(search);io.shutdown();super.onDestroy();}
}
