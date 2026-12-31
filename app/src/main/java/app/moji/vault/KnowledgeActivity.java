package app.moji.vault;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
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
public final class KnowledgeActivity extends MojiActivity {
    static final String EXTRA_EDIT_URL="knowledge.editUrl", EXTRA_OPEN_KIND="knowledge.kind", EXTRA_OPEN_ID="knowledge.id";
    static final String EXTRA_SHARED_KIND="knowledge.shared.kind",EXTRA_SHARED_TITLE="knowledge.shared.title",
            EXTRA_SHARED_URL="knowledge.shared.url",EXTRA_SHARED_BODY="knowledge.shared.body";
    private static final int LIST=0,DETAIL=1,EDIT=2,BATCH=40;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable search=this::refresh;
    private final Runnable scanIcons=this::loadVisibleIcons;
    private final List<PendingIcon> pendingIcons=new ArrayList<>();
    private final List<PendingIcon> activeIcons=new ArrayList<>();
    private List<String> cachedFolders=Collections.emptyList();
    private int page=LIST,filter=0,limit=BATCH;
    private int renderedTheme=-1,renderedStyle=-1;
    private volatile int generation;
    private String query="",folder="",kind="note",revision="",creationToken="";
    private long id;
    private boolean busy,external,readerLaunched,resumedBefore;
    private String[] initial;
    private KnowledgeEditorCompose editor;
    private KnowledgeFilterCompose filterControls;
    private KnowledgeHeaderCompose header;
    private FrameLayout root;
    private LinearLayout content,results;
    private View scrollLayer;
    private static final class PendingIcon {
        final ImageView target;final View fallback;final String url;
        PendingIcon(ImageView target,View fallback,String url){this.target=target;this.fallback=fallback;this.url=url;}
    }
    private static final class Item {
        String syncState="仅本机";boolean pinned;long id,modified;String kind,title,body,folder,tags,revision,url;
        static Item note(NotesStore.Row r){Item i=new Item();i.id=r.id;i.modified=r.modified;i.kind="note";i.title=r.title;i.body=r.body;i.folder=r.folder;i.tags=r.tags;i.revision=r.revision;i.url="";return i;}
        static Item link(Bookmarks.Row r){Item i=new Item();i.id=r.id;i.modified=r.modified;i.kind="web";i.title=r.title;i.body=r.note;i.folder=r.folder;i.tags=r.tags;i.revision=r.revision;i.url=r.url;return i;}
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);installPlatformBackPreview();getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(state!=null){
            query=state.getString("query","");folder=state.getString("folder","");filter=state.getInt("filter");limit=state.getInt("limit",BATCH);external=state.getBoolean("external");
            int restored=state.getInt("page");kind=state.getString("kind","note");id=state.getLong("id");revision=state.getString("revision","");creationToken=state.getString("creationToken","");
            if(restored==EDIT&&state.getStringArray("form")!=null){edit(kind,id,revision,state.getStringArray("form"));String[] original=state.getStringArray("initial");if(original!=null)initial=original;return;}
            if(restored==DETAIL&&id!=0){detail(kind,id);return;}
            if(restored==DETAIL&&getIntent().hasExtra(EXTRA_SHARED_KIND)){openShared();return;}
            list();return;
        }
        if(getIntent().hasExtra("fromCloud"))query=getIntent().getStringExtra("fromCloud");
        if(getIntent().hasExtra(EXTRA_SHARED_KIND)){external=true;openShared();return;}
        String link=WebAddress.absolute(getIntent().getStringExtra(EXTRA_EDIT_URL));
        if(link!=null){external=true;loadByUrl(link);return;}
        String openKind=getIntent().getStringExtra(EXTRA_OPEN_KIND);long openId=getIntent().getLongExtra(EXTRA_OPEN_ID,0);
        if(("note".equals(openKind)||"web".equals(openKind))&&openId>0){external=true;detail(openKind,openId);}else list();
    }
    private int dp(int value){return Ui.dp(this,value);}
    private void begin(int mode,String heading,Runnable back){
        boolean transition=root!=null&&page!=mode;
        main.removeCallbacks(search);main.removeCallbacks(scanIcons);cancelVisibleIcons();pendingIcons.clear();generation++;page=mode;results=null;filterControls=null;
        if(mode!=EDIT)editor=null;
        renderedTheme=Ui.theme(this);renderedStyle=Ui.style(this);
        root=new FrameLayout(this);LinearLayout screen=Ui.column(this);root.addView(screen,new FrameLayout.LayoutParams(-1,-1));
        header=new KnowledgeHeaderCompose(this,heading,mode==LIST,this::showAddMenu);
        screen.addView(header.getView(),new LinearLayout.LayoutParams(-1,-2));content=Ui.contentScroll(this,screen);scrollLayer=screen.getChildAt(screen.getChildCount()-1);Ui.window(this,root,transition);content.requestFocus();
    }
    private android.content.SharedPreferences shortcuts(){return getSharedPreferences("knowledge-shortcuts",0);}
    private java.util.Set<Long> pinned(String type){
        java.util.Set<Long> ids=new java.util.HashSet<>();
        for(String value:shortcuts().getStringSet(type,Collections.emptySet()))ids.add(Long.parseLong(value));
        return ids;
    }
    private void pin(Item item){
        java.util.Set<String> ids=new java.util.HashSet<>(shortcuts().getStringSet(item.kind,Collections.emptySet()));
        String key=String.valueOf(item.id);
        if(!ids.remove(key)){
            if(ids.size()>=50){Ui.confirm(this,"每类最多置顶 50 条");return;}
            ids.add(key);
        }
        shortcuts().edit().putStringSet(item.kind,ids).apply();
        refresh();
    }
    void useRule(String term,String group,int type){
        query=term;folder=group;filter=type;limit=BATCH;list();
    }
    void openCloud(){if(getIntent().hasExtra("fromCloud"))finish();else CloudActivity.library(this,query);}
    void storeRule(){
        if(query.trim().isEmpty()&&folder.isEmpty()&&filter==0){Ui.confirm(this,"请先输入关键词或选择分类");return;}
        java.util.Set<String> rules=new java.util.HashSet<>(shortcuts().getStringSet("rules",Collections.emptySet()));
        if(rules.size()>=12){Ui.confirm(this,"最多保存 12 组筛选");return;}
        rules.add(new org.json.JSONArray().put(query.trim()).put(folder).put(filter).toString());
        shortcuts().edit().putStringSet("rules",rules).apply();
        list();
    }
    private void list(){
        creationToken="";hideKeyboard();boolean mist=Ui.style(this)==DesignTokens.MIST;begin(LIST,mist?"收藏":"知识库",this::finish);int edge=mist?22:18;Ui.pad(content,edge,7,edge,104);
        Ui.add(content,KnowledgeRules.locationsView(this),4);
        KnowledgeSearchCompose searchControl=new KnowledgeSearchCompose(this,query,value->{query=value;limit=BATCH;generation++;main.removeCallbacks(search);main.postDelayed(search,180);},()->{hideKeyboard();refresh();});
        Ui.add(content,searchControl.getView(),2);
        filterControls=new KnowledgeFilterCompose(this,filter,this::setFilter,this::setFolder);
        filterControls.updateFolders(cachedFolders,folder);Ui.add(content,filterControls.getView(),8);
        Ui.add(content,KnowledgeRules.view(this),0);
        results=Ui.column(this);Ui.add(content,results,8);
        scrollLayer.setOnScrollChangeListener((v,x,y,oldX,oldY)->{main.removeCallbacks(scanIcons);main.postDelayed(scanIcons,100);});
        scrollLayer.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
            if(l!=oldL||t!=oldT||r!=oldR||b!=oldB){main.removeCallbacks(scanIcons);main.post(scanIcons);}
        });
        TextView local=Ui.muted(this,"本机保存 · 可在备份与恢复中创建加密备份");local.setTextSize(12);Ui.add(content,local,24);
        if(!Ui.apple(this))floatingAdd();refresh();
    }
    private void setFilter(int next){
        if(next<0||next>2||filter==next)return;filter=next;limit=BATCH;
        if(filterControls!=null)filterControls.setType(next);main.removeCallbacks(search);refresh();
    }
    private void setFolder(String next){
        if(next.equals(folder))return;folder=next;limit=BATCH;
        if(filterControls!=null)filterControls.setFolder(next);main.removeCallbacks(search);refresh();
    }
    private void floatingAdd(){
        FloatingAdd.attach(this,root,scrollLayer,"新建记录",this::showAddMenu);
    }
    private void showAddMenu(View plus){
        new GlassMenu(this,plus,scrollLayer).title("新建")
            .item("pen-tool","写笔记",()->edit("note",0,"",new String[]{"","","",folder,""}))
            .item("globe","保存网页",()->edit("web",0,"",new String[]{"","","",folder,""}))
            .item("arrow","打开网页",()->startActivity(new Intent(this,WebActivity.class).putExtra("startAction","address"))).show();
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
                java.util.Set<Long> pn=pinned("note"),pw=pinned("web");
                if(selected!=2)for(NotesStore.Row r:notes.rows(term,current,max+1,pn)){Item item=Item.note(r);item.pinned=pn.contains(r.id);items.add(item);}
                if(ticket!=generation)return;
                if(selected!=1)for(Bookmarks.Row r:links.rows(term,current,max+1,pw)){Item item=Item.link(r);item.pinned=pw.contains(r.id);items.add(item);}
                Collections.sort(items,(a,b)->{if(a.pinned!=b.pinned)return a.pinned?-1:1;int c=Long.compare(b.modified,a.modified);if(c!=0)return c;c=a.kind.compareTo(b.kind);return c!=0?c:Long.compare(b.id,a.id);});
                boolean more=items.size()>max;if(more)items=new ArrayList<>(items.subList(0,max));final List<Item> finalItems=items;
                try{
                    android.content.SharedPreferences state=LibraryDevice.links(this);
                    if(state!=null)for(Item item:finalItems)item.syncState=LibraryDevice.label(state,item.kind.equals("web")?-item.id:item.id,item.revision);
                }catch(Exception ignored){}
                runOnUiThread(()->{if(ticket!=generation||isDestroyed()||isFinishing()||page!=LIST)return;folder=current;renderFolders(new ArrayList<>(names));renderItems(finalItems,more);});
            }catch(RuntimeException failure){runOnUiThread(()->{if(ticket!=generation||results==null||isDestroyed())return;results.removeAllViews();Ui.add(results,KnowledgeMessagesCompose.create(this,"","暂时无法读取知识库","重试",this::refresh),12);});}
        });
    }
    private void renderFolders(List<String> names){
        cachedFolders=new ArrayList<>(names);
        if(filterControls!=null)filterControls.updateFolders(names,folder);
    }
    private void renderItems(List<Item> items,boolean more){
        main.removeCallbacks(scanIcons);cancelVisibleIcons();pendingIcons.clear();results.removeAllViews();
        if(items.isEmpty()){
            boolean filtered=!query.trim().isEmpty()||!folder.isEmpty()||filter!=0;
            Ui.add(results,KnowledgeMessagesCompose.create(this,filtered?"没有找到记录":"还没有记录",filtered?"试试其他类型、文件夹或关键词。":Ui.apple(this)?"点击右上角，写笔记或保存网页。":"点击右下角的新建按钮，写笔记或保存网页。","",null),32);return;
        }
        final List<Item> shown=new ArrayList<>(items);
        List<KnowledgeEntry> rows=new ArrayList<>();
        for(Item item:shown){
            boolean web=item.kind.equals("web");
            String preview;
            if(web){String host=android.net.Uri.parse(item.url).getHost();preview=host==null||host.isEmpty()?item.url:host;}
            else preview=item.body.trim().isEmpty()?"暂无正文":item.body.trim();
            String meta=item.syncState+" · "+DateFormat.getDateInstance(DateFormat.SHORT).format(item.modified)+(item.folder.isEmpty()?"":"  ·  "+item.folder)+(item.tags.trim().isEmpty()?"":"  ·  #"+item.tags);
            rows.add(new KnowledgeEntry((item.pinned?"置顶 · ":"")+item.title,preview,meta,web,item.url));
        }
        KnowledgeEntries.attach(this,results,rows,new KnowledgeEntriesActions(){
            @Override public void open(int index){Item item=shown.get(index);if(item.kind.equals("web"))KnowledgeActivity.this.open(item.url);else KnowledgeActivity.this.detail(item.kind,item.id);}
            @Override public void options(int index,View anchor){
                Item item=shown.get(index);boolean web=item.kind.equals("web");
                new GlassMenu(KnowledgeActivity.this,anchor,scrollLayer).title("记录操作")
                    .item("book-open-text",item.pinned?"取消置顶":"置顶",()->pin(item))
                    .item("book-open-text",web?"查看网页笔记":"查看笔记",()->detail(item.kind,item.id))
                    .item("book-open-text","用 AI 整理…",()->StudioActivity.review(KnowledgeActivity.this,item.title,item.body,item.url))
                    .item("globe","同步到云端…",()->CloudActivity.send(KnowledgeActivity.this,item.title,item.url,item.body,web?-item.id:item.id,item.revision,item.tags))
                    .item("pen-tool","编辑记录",()->edit(item.kind,item.id,item.revision,formOf(item))).show();
            }
            @Override public void iconAttached(ImageView target,View fallback,String url){
                if(page!=LIST||results==null||isDestroyed())return;
                pendingIcons.add(new PendingIcon(target,fallback,url));
                target.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                    if(l!=ol||t!=ot||r!=or||b!=ob){main.removeCallbacks(scanIcons);main.postDelayed(scanIcons,100);}
                });
                main.removeCallbacks(scanIcons);main.postDelayed(scanIcons,100);
            }
            @Override public void iconDetached(ImageView target){
                WebsiteIcon.cancel(target);
                pendingIcons.removeIf(item->item.target==target);
                activeIcons.removeIf(item->item.target==target);
            }
        });
        if(more)Ui.add(results,KnowledgeMessagesCompose.create(this,"","","显示更多",()->{limit+=BATCH;refresh();}),12);
        View rendered=results;android.view.ViewTreeObserver.OnPreDrawListener ready=new android.view.ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){if(rendered.getViewTreeObserver().isAlive())rendered.getViewTreeObserver().removeOnPreDrawListener(this);
                if(page==LIST&&results==rendered)loadVisibleIcons();return true;}
        };rendered.getViewTreeObserver().addOnPreDrawListener(ready);
    }
    private void loadVisibleIcons(){
        if(page!=LIST||isDestroyed()||isFinishing())return;Rect visible=new Rect();
        java.util.Iterator<PendingIcon> active=activeIcons.iterator();
        while(active.hasNext()){PendingIcon item=active.next();if(!item.target.isShown()||!item.target.getGlobalVisibleRect(visible)){
            WebsiteIcon.cancel(item.target);if(item.target.getDrawable()==null)pendingIcons.add(item);active.remove();
        }}
        java.util.Iterator<PendingIcon> it=pendingIcons.iterator();
        while(it.hasNext()){PendingIcon item=it.next();if(item.target.isShown()&&item.target.getGlobalVisibleRect(visible)){
            it.remove();java.lang.ref.WeakReference<View> fallback=new java.lang.ref.WeakReference<>(item.fallback);
            activeIcons.add(item);
            WebsiteIcon.bind(item.target,item.url,()->{View view=fallback.get();if(view!=null)view.setVisibility(View.INVISIBLE);});
        }}
    }
    private void cancelVisibleIcons(){
        for(PendingIcon item:activeIcons)WebsiteIcon.cancel(item.target);
        activeIcons.clear();
    }
    private void loadByUrl(String link){
        begin(DETAIL,"知识库",this::finish);Ui.add(content,KnowledgeMessagesCompose.create(this,"","正在读取…","",null),12);int ticket=generation;
        io.execute(()->{Bookmarks.Row row=null;try{row=Bookmarks.get(this).forUrl(link);}catch(RuntimeException ignored){}final Bookmarks.Row value=row;runOnUiThread(()->{if(ticket!=generation||isDestroyed())return;if(value==null){Toast.makeText(this,"网页记录不存在",Toast.LENGTH_SHORT).show();finish();}else{Item item=Item.link(value);edit("web",item.id,item.revision,formOf(item));}});});
    }
    private static String extra(Intent intent,String key){String value=intent.getStringExtra(key);return value==null?"":value;}
    private boolean externalEditor(){return external&&(getIntent().hasExtra(EXTRA_EDIT_URL)||getIntent().hasExtra(EXTRA_SHARED_KIND));}
    private void openShared(){
        Intent incoming=getIntent();String type=extra(incoming,EXTRA_SHARED_KIND),label=extra(incoming,EXTRA_SHARED_TITLE);
        if(!"web".equals(type)){edit("note",0,"",new String[]{label,"",extra(incoming,EXTRA_SHARED_BODY),"",""});return;}
        String link=WebAddress.absolute(extra(incoming,EXTRA_SHARED_URL));
        if(link==null){Toast.makeText(this,"网页地址无效",Toast.LENGTH_SHORT).show();finish();return;}
        begin(DETAIL,"知识库",this::finish);Ui.add(content,KnowledgeMessagesCompose.create(this,"","正在查找…","",null),12);int ticket=generation;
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
        kind=itemKind;id=itemId;begin(DETAIL,itemKind.equals("note")?"笔记":"网页记录",this::onBackPressed);Ui.add(content,KnowledgeMessagesCompose.create(this,"","正在读取…","",null),10);int ticket=generation;
        io.execute(()->{Item found=null;try{if(itemKind.equals("note")){NotesStore.Row r=NotesStore.get(this).find(itemId);if(r!=null)found=Item.note(r);}else{Bookmarks.Row r=Bookmarks.get(this).find(itemId);if(r!=null)found=Item.link(r);}}catch(RuntimeException ignored){}final Item item=found;
            runOnUiThread(()->{if(ticket!=generation||isDestroyed())return;if(item==null){Toast.makeText(this,"记录不存在或暂时无法读取",Toast.LENGTH_SHORT).show();if(external)finish();else list();return;}renderDetail(item);});});
    }
    private void renderDetail(Item item){
        content.removeAllViews();revision=item.revision;header.setEdit(()->edit(item.kind,item.id,item.revision,formOf(item)));
        String info=(item.folder.isEmpty()?"":item.folder+"  ·  ")+"更新于 "+DateFormat.getDateInstance(DateFormat.MEDIUM).format(item.modified);
        KnowledgeEntries.attachDetail(this,content,item.title,info,item.tags,item.kind.equals("web"),item.url,item.body,()->open(item.url));
    }
    private void open(String link){readerLaunched=true;hideKeyboard();WebOpener.open(this,link);}
    private String[] formOf(Item item){return new String[]{item.title,item.url,item.body,item.folder,item.tags};}
    private void edit(String itemKind,long itemId,String rev,String[] values){
        if(itemId==0&&"note".equals(itemKind)){if(creationToken.isEmpty())creationToken=java.util.UUID.randomUUID().toString();}
        else creationToken="";
        hideKeyboard();kind=itemKind;id=itemId;revision=rev;initial=values.clone();boolean isWeb=itemKind.equals("web");
        begin(EDIT,itemId==0?(isWeb?"保存网页":"新建笔记"):(isWeb?"编辑网页记录":"编辑笔记"),this::onBackPressed);
        editor=new KnowledgeEditorCompose(this,isWeb,values,itemId!=0,getIntent().hasExtra(EXTRA_SHARED_KIND),this::save,()->
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("删除这条记录？").setMessage("这条记录及其中的笔记将从此设备移除。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->persist(true))));
        Ui.add(content,editor.getView(),0);
    }
    private String[] form(){return editor==null?new String[]{"","","","",""}:editor.form();}
    private void save(){if(kind.equals("web")&&WebAddress.input(form()[1])==null){editor.invalidUrl();return;}persist(false);}
    private void persist(boolean delete){
        if(busy||editor==null)return;busy=true;editor.setBusy(true);String[] fields=form();long entry=id;String type=kind,rev=revision,token=creationToken;
        io.execute(()->{String failure=null;try{
            if(type.equals("web")){Bookmarks db=Bookmarks.get(this);if(delete){if(!db.remove(entry,rev))throw new IllegalStateException("记录已变更，请重新打开");}else db.save(entry,rev,fields[1],fields[0],fields[3],fields[4],fields[2]);}
            else{NotesStore db=NotesStore.get(this);if(delete){if(!db.remove(entry,rev))throw new IllegalStateException("记录已变更，请重新打开");}else db.save(entry,rev,fields[0],fields[2],fields[3],fields[4],token);}
        }catch(IllegalArgumentException|IllegalStateException issue){failure=issue.getMessage();}catch(RuntimeException issue){failure="存储暂不可用，请重试";}final String message=failure;
            runOnUiThread(()->{if(isDestroyed()||isFinishing())return;busy=false;if(editor!=null)editor.setBusy(false);if(message!=null){if(editor!=null)editor.setMessage(message);return;}
                String result=delete?"已删除":"已保存";
                if(externalEditor() || (external && (delete || entry==0))){
                    Toast.makeText(this,result,Toast.LENGTH_SHORT).show();finish();return;
                }
                if(!delete&&entry!=0)detail(type,entry);else list();
                Ui.confirm(this,result);});});
    }
    private void leaveEditor(){hideKeyboard();if(externalEditor())finish();else if(id!=0)detail(kind,id);else list();}
    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this)||busy)return;
        if(page==EDIT){if(!Arrays.equals(initial,form()))GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->leaveEditor()));else leaveEditor();}
        else if(page==DETAIL){hideKeyboard();if(external)finish();else list();}else{hideKeyboard();super.onBackPressed();}
    }
    private void hideKeyboard(){View focus=getCurrentFocus();if(focus!=null){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}}
    @Override protected void onResume(){
        super.onResume();boolean returned=readerLaunched;readerLaunched=false;
        boolean firstResume=!resumedBefore;resumedBefore=true;
        if(renderedTheme!=Ui.theme(this)||renderedStyle!=Ui.style(this)){
            if(page==EDIT&&editor!=null&&!busy){
                String[] draft=form(),original=initial;
                edit(kind,id,revision,draft);initial=original;
            }else if(page==DETAIL&&id!=0)detail(kind,id);
            else if(page==LIST)list();
            return;
        }
        if(page==LIST&&results!=null&&!firstResume)refresh();else if(returned&&page==DETAIL&&id!=0)detail(kind,id);
    }
    @Override protected void onPause(){GlassMenu.dismiss(this);main.removeCallbacks(search);main.removeCallbacks(scanIcons);cancelVisibleIcons();if(page==LIST)generation++;super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("query",query);out.putString("folder",folder);out.putInt("filter",filter);out.putInt("limit",limit);out.putInt("page",page);out.putBoolean("external",external);out.putString("kind",kind);out.putLong("id",id);out.putString("revision",revision);if(page==EDIT&&editor!=null){out.putString("creationToken",creationToken);out.putStringArray("form",form());out.putStringArray("initial",initial);}}
    @Override protected void onDestroy(){generation++;main.removeCallbacks(search);main.removeCallbacks(scanIcons);cancelVisibleIcons();pendingIcons.clear();io.shutdown();super.onDestroy();}
}
