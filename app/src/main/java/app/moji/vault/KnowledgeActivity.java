package app.moji.vault;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A local notebook for text and web references; bookmarks stay in the existing store. */
public final class KnowledgeActivity extends MojiActivity {
    static final String EXTRA_EDIT_URL="knowledge.editUrl", EXTRA_OPEN_KIND="knowledge.kind", EXTRA_OPEN_ID="knowledge.id";
    static final String EXTRA_SHARED_KIND="knowledge.shared.kind",EXTRA_SHARED_TITLE="knowledge.shared.title",
            EXTRA_SHARED_URL="knowledge.shared.url",EXTRA_SHARED_BODY="knowledge.shared.body";
    private static final int LIST=0,DETAIL=1,EDIT=2,BATCH=40;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable search=this::refresh;
    private int page=LIST,filter=0,limit=BATCH;
    private volatile int generation;
    private String query="",folder="",kind="note",revision="";
    private long id;
    private boolean busy,external,readerLaunched;
    private String[] initial;
    private EditText title,url,body,folderField,tags,searchField;
    private FrameLayout root;
    private LinearLayout bar,content,results,filters;
    private View scrollLayer;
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
            if(restored==DETAIL&&getIntent().hasExtra(EXTRA_SHARED_KIND)){openShared();return;}
            list();return;
        }
        if(getIntent().hasExtra(EXTRA_SHARED_KIND)){external=true;openShared();return;}
        String link=WebAddress.absolute(getIntent().getStringExtra(EXTRA_EDIT_URL));
        if(link!=null){external=true;loadByUrl(link);return;}
        String openKind=getIntent().getStringExtra(EXTRA_OPEN_KIND);long openId=getIntent().getLongExtra(EXTRA_OPEN_ID,0);
        if(("note".equals(openKind)||"web".equals(openKind))&&openId>0){external=true;detail(openKind,openId);}else list();
    }
    private int dp(int value){return Ui.dp(this,value);}
    private void begin(int mode,String heading,Runnable back){
        main.removeCallbacks(search);generation++;page=mode;results=null;filters=null;
        root=new FrameLayout(this);LinearLayout screen=Ui.column(this);root.addView(screen,new FrameLayout.LayoutParams(-1,-1));
        bar=Ui.row(this);Ui.pad(bar,18,6,18,6);bar.setMinimumHeight(dp(60));
        TextView label=Ui.label(this,heading,mode==LIST?25:22,true);label.setAccessibilityHeading(true);bar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        screen.addView(bar);content=Ui.contentScroll(this,screen);scrollLayer=screen.getChildAt(screen.getChildCount()-1);Ui.window(this,root);content.requestFocus();
    }
    private ToolIcon action(String glyph,String description,Runnable click){
        ToolIcon icon=new ToolIcon(this,glyph,Ui.fg(this),19);icon.setContentDescription(description);icon.setBackground(Glass.control(this,Ui.surface(this),24));icon.setFocusable(true);icon.setOnClickListener(v->click.run());return icon;
    }
    private void list(){
        hideKeyboard();begin(LIST,"知识库",this::finish);Ui.pad(content,18,7,18,104);
        String current=filter==0?"全部内容":filter==1?"笔记":"网页";
        String visible=filter==0&&getResources().getConfiguration().fontScale>=1.5f?"全部":current;
        LinearLayout scope=HeaderChip.create(this,"",visible,true,"筛选记录，当前"+current);bar.addView(scope,new LinearLayout.LayoutParams(-2,dp(48)));
        scope.setOnClickListener(v->new GlassMenu(this,scope,scrollLayer).title("内容范围")
            .item(filter==0?"check":"book-open","全部记录",()->setFilter(0))
            .item(filter==1?"check":"book-open-text","仅笔记",()->setFilter(1))
            .item(filter==2?"check":"globe","仅网页",()->setFilter(2)).show());
        searchField=Ui.field(this,"搜索标题、内容或标签");searchField.setContentDescription("搜索知识库");searchField.setSingleLine(true);searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);searchField.setText(query);
        LinearLayout searchBar=WebViews.field(this,searchField,R.drawable.web_search,null);
        ToolIcon clear=new ToolIcon(this,"close",Ui.mutedColor(this),16);Ui.interactive(clear,Color.TRANSPARENT,24);clear.setContentDescription("清除搜索");
        clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);clear.setOnClickListener(v->searchField.setText(""));searchBar.addView(clear,new LinearLayout.LayoutParams(dp(48),dp(48)));
        Ui.add(content,searchBar,2);
        searchField.addTextChangedListener(watch(()->{query=searchField.getText().toString();clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);limit=BATCH;generation++;main.removeCallbacks(search);main.postDelayed(search,180);}));
        searchField.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){hideKeyboard();refresh();return true;}return false;});
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);filters=Ui.row(this);strip.addView(filters);Ui.add(content,strip,13);
        results=Ui.column(this);Ui.add(content,results,8);
        TextView local=Ui.muted(this,"仅本机保存 · 不含在密码库备份中");local.setTextSize(12);Ui.add(content,local,24);
        floatingAdd();refresh();
    }
    private void setFilter(int next){if(filter==next)return;filter=next;limit=BATCH;list();}
    private void floatingAdd(){
        FloatingAdd.attach(this,root,scrollLayer,"新建记录",plus->new GlassMenu(this,plus,scrollLayer).title("新建")
            .item("pen-tool","写笔记",()->edit("note",0,"",new String[]{"","","",folder,""}))
            .item("globe","保存网页",()->edit("web",0,"",new String[]{"","","",folder,""}))
            .item("arrow","打开网页",()->startActivity(new Intent(this,WebActivity.class).putExtra("startAction","address"))).show());
    }
    private TextWatcher watch(Runnable action){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){action.run();}public void afterTextChanged(Editable e){}};}
    private void refresh(){
        if(page!=LIST||results==null||io.isShutdown())return;
        int ticket=++generation,selected=filter,max=limit;String term=query,selectedFolder=folder;
        io.execute(()->{
            if(ticket!=generation)return;
            try{
                NotesStore notes=NotesStore.get(this);Bookmarks links=Bookmarks.get(this);
                TreeSet<String> names=new TreeSet<>((a,b)->{int order=String.CASE_INSENSITIVE_ORDER.compare(a,b);return order!=0?order:a.compareTo(b);});names.addAll(notes.folders());names.addAll(links.folders());names.remove("");
                if(ticket!=generation)return;
                String current=names.contains(selectedFolder)?selectedFolder:"";List<Item> items=new ArrayList<>();
                if(selected!=2)for(NotesStore.Row r:notes.rows(term,current,max+1))items.add(Item.note(r));
                if(ticket!=generation)return;
                if(selected!=1)for(Bookmarks.Row r:links.rows(term,current,max+1))items.add(Item.link(r));
                Collections.sort(items,(a,b)->{int c=Long.compare(b.modified,a.modified);if(c!=0)return c;c=a.kind.compareTo(b.kind);return c!=0?c:Long.compare(b.id,a.id);});
                boolean more=items.size()>max;if(more)items=new ArrayList<>(items.subList(0,max));final List<Item> finalItems=items;
                runOnUiThread(()->{if(ticket!=generation||isDestroyed()||isFinishing()||page!=LIST)return;folder=current;renderFolders(new ArrayList<>(names));renderItems(finalItems,more);});
            }catch(RuntimeException failure){runOnUiThread(()->{if(ticket!=generation||results==null||isDestroyed())return;results.removeAllViews();Ui.add(results,Ui.muted(this,"暂时无法读取知识库"),12);Ui.add(results,Ui.button(this,"重试",false,this::refresh),8);});}
        });
    }
    private void renderFolders(List<String> names){
        filters.removeAllViews();if(names.isEmpty())return;names.add(0,"");
        for(String name:names){boolean selected=name.equals(folder);TextView chip=Ui.label(this,name.isEmpty()?"全部文件夹":name,13,selected);Ui.pad(chip,11,7,11,7);chip.setTextColor(selected?Ui.fg(this):Ui.mutedColor(this));Ui.interactive(chip,selected?Ui.raised(this):Color.TRANSPARENT,16);chip.setOnClickListener(v->{folder=name;limit=BATCH;refresh();});filters.addView(chip);}
    }
    private void renderItems(List<Item> items,boolean more){
        results.removeAllViews();
        if(items.isEmpty()){
            boolean filtered=!query.trim().isEmpty()||!folder.isEmpty()||filter!=0;
            LinearLayout empty=Ui.column(this);Ui.pad(empty,4,32,4,10);
            TextView title=Ui.label(this,filtered?"没有找到记录":"还没有记录",18,true);Ui.add(empty,title,0);
            TextView message=Ui.muted(this,filtered?"试试其他关键词或文件夹。":"点击右下角的新建按钮，写笔记或保存网页。");message.setLineSpacing(dp(3),1f);Ui.add(empty,message,9);
            Ui.add(results,empty,0);return;
        }
        Map<String,List<Item>> groups=new LinkedHashMap<>();
        for(Item item:items)groups.computeIfAbsent(dayGroup(item.modified),key->new ArrayList<>()).add(item);
        for(Map.Entry<String,List<Item>> group:groups.entrySet()){
            TextView label=Ui.label(this,group.getKey(),13,true);label.setTextColor(Ui.mutedColor(this));label.setAccessibilityHeading(true);Ui.add(results,label,14);
            LinearLayout block=Ui.column(this);block.setBackground(Ui.shape(this,Ui.surface(this),20));Ui.pad(block,6,4,6,4);
            int index=0;for(Item item:group.getValue()){
                if(index++>0){View rule=new View(this);rule.setBackgroundColor(Ui.line(this));LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));line.leftMargin=dp(42);line.rightMargin=dp(10);block.addView(rule,line);}
                addEntry(block,item);
            }
            Ui.add(results,block,8);
        }
        if(more)Ui.add(results,Ui.button(this,"显示更多",false,()->{limit+=BATCH;refresh();}),12);
    }
    private String dayGroup(long timestamp){
        LocalDate date=Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate();long days=ChronoUnit.DAYS.between(date,LocalDate.now());
        if(days<=0)return "今天";if(days==1)return "昨天";if(days<=7)return "近 7 天";if(days<=30)return "近 30 天";return "更早";
    }
    private void addEntry(LinearLayout block,Item item){
        boolean web=item.kind.equals("web");LinearLayout line=Ui.row(this);
        LinearLayout hit=Ui.row(this);Ui.pad(hit,10,12,2,12);Ui.interactive(hit,Color.TRANSPARENT,15);
        ToolIcon symbol=new ToolIcon(this,web?"globe":"book-open-text",Ui.mutedColor(this),17);symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.setBaselineAligned(false);hit.addView(symbol,new LinearLayout.LayoutParams(dp(26),dp(28)));
        LinearLayout words=Ui.column(this);Ui.pad(words,7,0,0,0);TextView heading=Ui.label(this,item.title,16,true);heading.setMaxLines(2);heading.setEllipsize(TextUtils.TruncateAt.END);words.addView(heading);
        String preview=item.body.trim().isEmpty()?(web?item.url:"暂无正文"):item.body.trim();TextView detail=Ui.muted(this,preview);if(web)detail.setSingleLine(true);else detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);detail.setLineSpacing(dp(2),1f);Ui.add(words,detail,5);
        String meta=DateFormat.getDateInstance(DateFormat.SHORT).format(item.modified)+(item.folder.isEmpty()?"":"  ·  "+item.folder)+(item.tags.trim().isEmpty()?"":"  ·  #"+item.tags);
        TextView foot=Ui.muted(this,meta);foot.setTextSize(12);foot.setSingleLine();foot.setEllipsize(TextUtils.TruncateAt.END);Ui.add(words,foot,8);
        hit.addView(words,new LinearLayout.LayoutParams(0,-2,1));hit.setContentDescription(item.title+"，"+(web?"网页，点击打开":"笔记，点击查看")+"，"+preview);
        hit.setOnClickListener(v->{if(web)open(item.url);else detail(item.kind,item.id);});line.addView(hit,new LinearLayout.LayoutParams(0,-2,1));
        ToolIcon options=new ToolIcon(this,"ellipsis",Ui.mutedColor(this),20);Ui.interactive(options,Color.TRANSPARENT,15);options.setContentDescription("更多操作："+item.title);
        options.setOnClickListener(v->new GlassMenu(this,options,scrollLayer).title("记录操作")
            .item("book-open-text",web?"查看网页笔记":"查看笔记",()->detail(item.kind,item.id))
            .item("pen-tool","编辑记录",()->edit(item.kind,item.id,item.revision,formOf(item))).show());
        line.addView(options,new LinearLayout.LayoutParams(dp(44),dp(48)));block.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    private void loadByUrl(String link){
        begin(DETAIL,"知识库",this::finish);Ui.add(content,Ui.muted(this,"正在读取…"),12);int ticket=generation;
        io.execute(()->{Bookmarks.Row row=null;try{row=Bookmarks.get(this).forUrl(link);}catch(RuntimeException ignored){}final Bookmarks.Row value=row;runOnUiThread(()->{if(ticket!=generation||isDestroyed())return;if(value==null){Toast.makeText(this,"网页记录不存在",Toast.LENGTH_SHORT).show();finish();}else{Item item=Item.link(value);edit("web",item.id,item.revision,formOf(item));}});});
    }
    private static String extra(Intent intent,String key){String value=intent.getStringExtra(key);return value==null?"":value;}
    private boolean externalEditor(){return external&&(getIntent().hasExtra(EXTRA_EDIT_URL)||getIntent().hasExtra(EXTRA_SHARED_KIND));}
    private void openShared(){
        Intent incoming=getIntent();String type=extra(incoming,EXTRA_SHARED_KIND),label=extra(incoming,EXTRA_SHARED_TITLE);
        if(!"web".equals(type)){edit("note",0,"",new String[]{label,"",extra(incoming,EXTRA_SHARED_BODY),"",""});return;}
        String link=WebAddress.absolute(extra(incoming,EXTRA_SHARED_URL));
        if(link==null){Toast.makeText(this,"网页地址无效",Toast.LENGTH_SHORT).show();finish();return;}
        begin(DETAIL,"知识库",this::finish);Ui.add(content,Ui.muted(this,"正在查找…"),12);int ticket=generation;
        io.execute(()->{
            Bookmarks.Row found=null;boolean failed=false;
            try{found=Bookmarks.get(this).forUrl(link);}catch(RuntimeException error){failed=true;}
            final Bookmarks.Row existing=found;final boolean unavailable=failed;
            runOnUiThread(()->{if(ticket!=generation||isDestroyed()||isFinishing())return;
                if(unavailable){Toast.makeText(this,"知识库暂时无法读取",Toast.LENGTH_SHORT).show();finish();}
                else if(existing!=null){Item item=Item.link(existing);edit("web",item.id,item.revision,formOf(item));}
                else edit("web",0,"",new String[]{label,link,"","",""});
            });
        });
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
    static Intent readerIntent(Activity owner,String link){return new Intent(owner,ReaderActivity.class).putExtra(ReaderActivity.EXTRA_URL,link).putExtra(ReaderActivity.EXTRA_COLOR,Ui.bg(owner)).putExtra(ReaderActivity.EXTRA_PALETTE,new int[]{Ui.surface(owner),Ui.fg(owner),Ui.mutedColor(owner),Ui.accent(owner)}).putExtra(ReaderActivity.EXTRA_STYLE,Ui.style(owner));}
    private void open(String link){readerLaunched=true;hideKeyboard();startActivity(readerIntent(this,link));}
    private String[] formOf(Item item){return new String[]{item.title,item.url,item.body,item.folder,item.tags};}
    private void edit(String itemKind,long itemId,String rev,String[] values){
        hideKeyboard();kind=itemKind;id=itemId;revision=rev;initial=values.clone();boolean isWeb=itemKind.equals("web");
        begin(EDIT,itemId==0?(isWeb?"保存网页":"新建笔记"):(isWeb?"编辑网页记录":"编辑笔记"),this::onBackPressed);
        save=Ui.button(this,"保存",true,this::save);
        title=editorInput("标题",isWeb?"网页标题":"标题",values[0],160,false);title.setTextSize(25);title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));title.setMinHeight(dp(54));Ui.add(content,title,6);
        if(isWeb){
            LinearLayout address=Ui.row(this);address.setBackground(Ui.shape(this,Ui.surface(this),15));Ui.pad(address,12,0,12,0);
            ToolIcon globe=new ToolIcon(this,"globe",Ui.mutedColor(this),18);globe.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);address.addView(globe,new LinearLayout.LayoutParams(dp(25),dp(40)));
            url=editorInput("网址","粘贴网页地址",values[1],8192,false);url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);Ui.pad(url,8,5,0,5);address.addView(url,new LinearLayout.LayoutParams(0,dp(50),1));Ui.add(content,address,8);
        }else url=null;
        body=editorInput(isWeb?"笔记":"正文",isWeb?"写下关于这个网页的想法…":"开始记录…",values[2],isWeb?14000:50000,true);body.setMinHeight(dp(isWeb?155:220));Ui.add(content,body,isWeb?17:12);
        TextView organize=Ui.label(this,"整理",13,true);organize.setTextColor(Ui.mutedColor(this));Ui.add(content,organize,17);
        LinearLayout metadata=Ui.column(this);metadata.setBackground(Ui.shape(this,Ui.surface(this),18));Ui.pad(metadata,14,2,14,2);
        folderField=metadataField(metadata,"文件夹",isWeb?"常用网页":"未分类",values[3],80);
        View separator=new View(this);separator.setBackgroundColor(Ui.line(this));metadata.addView(separator,new LinearLayout.LayoutParams(-1,dp(1)));
        tags=metadataField(metadata,"标签","用逗号分隔",values[4],240);Ui.add(content,metadata,8);
        if(getIntent().hasExtra(EXTRA_SHARED_KIND)){TextView local=Ui.muted(this,"本机知识库未加密 · 不含在密码库备份中");local.setTextSize(12);Ui.add(content,local,12);}
        error=Ui.muted(this,"");error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.add(content,error,10);
        if(itemId!=0)Ui.add(content,Ui.button(this,"删除记录",false,()->GlassDialogs.show(GlassDialogs.builder(this).setTitle("删除这条记录？").setMessage("这条记录及其中的笔记将从此设备移除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->persist(true)))),20);
        Ui.add(content,save,itemId!=0?10:20);
    }
    private EditText editorInput(String name,String hint,String value,int max,boolean multi){
        EditText input=Ui.field(this,hint);input.setContentDescription(name);input.setBackgroundColor(Color.TRANSPARENT);Ui.pad(input,0,8,0,8);input.setSingleLine(!multi);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        if(multi){input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(6);input.setMaxLines(24);input.setGravity(Gravity.TOP|Gravity.START);input.setTextSize(16);input.setLineSpacing(dp(4),1f);}
        input.setText(value);return input;
    }
    private EditText metadataField(LinearLayout container,String name,String hint,String value,int max){
        LinearLayout row=Ui.row(this);TextView label=Ui.label(this,name,14,true);row.addView(label,new LinearLayout.LayoutParams(dp(72),-2));
        EditText input=editorInput(name,hint,value,max,false);input.setTextSize(14);input.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);row.addView(input,new LinearLayout.LayoutParams(0,dp(51),1));container.addView(row);return input;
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
                Toast.makeText(this,delete?"已删除":"已保存",Toast.LENGTH_SHORT).show();if(externalEditor()){finish();return;}if(!delete&&entry!=0)detail(type,entry);else if(external)finish();else list();});});
    }
    private void leaveEditor(){hideKeyboard();if(externalEditor())finish();else if(id!=0)detail(kind,id);else list();}
    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this)||busy)return;
        if(page==EDIT){if(!Arrays.equals(initial,form()))GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->leaveEditor()));else leaveEditor();}
        else if(page==DETAIL){hideKeyboard();if(external)finish();else list();}else{hideKeyboard();super.onBackPressed();}
    }
    private void hideKeyboard(){View focus=getCurrentFocus();if(focus!=null){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}}
    @Override protected void onResume(){super.onResume();boolean returned=readerLaunched;readerLaunched=false;if(page==LIST&&results!=null)refresh();else if(returned&&page==DETAIL&&id!=0)detail(kind,id);}
    @Override protected void onPause(){GlassMenu.dismiss(this);main.removeCallbacks(search);if(page==LIST)generation++;super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("query",query);out.putString("folder",folder);out.putInt("filter",filter);out.putInt("limit",limit);out.putInt("page",page);out.putBoolean("external",external);out.putString("kind",kind);out.putLong("id",id);out.putString("revision",revision);if(page==EDIT&&title!=null){out.putStringArray("form",form());out.putStringArray("initial",initial);}}
    @Override protected void onDestroy(){generation++;main.removeCallbacks(search);io.shutdown();super.onDestroy();}
}
