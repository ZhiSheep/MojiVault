package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WebActivity extends MojiActivity {
    static final String EXTRA_EDIT="web.editUrl";
    public static final String EXTRA_MANAGE = "web.manage";
    private static final int START=0, LIBRARY=1, EDIT=2, BATCH=40;

    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable search=this::refresh;
    private int page=START, editorOrigin=LIBRARY, resultLimit=BATCH, queryGeneration;
    private int homeScroll, libraryScroll;
    private long editingId;
    private String revision="", draftAddress="", query="", selectedFolder="";
    private String[] initialForm;
    private WebStartCompose addressControl;
    private KnowledgeSearchCompose searchControl;
    private KnowledgeFoldersCompose folderControls;
    private KnowledgeEditorCompose editor;
    private LinearLayout body, rows;
    private FrameLayout screenRoot;private View scrollLayer;

    private boolean busy, foreground;
    private final ResultReceiver savedInReader=new ResultReceiver(handler){
        @Override protected void onReceiveResult(int code,Bundle data){
            if(foreground&&!isDestroyed()&&!isFinishing())refresh();
        }
    };

    public static int bookmarkCount(Context context) {
        return Bookmarks.count(context);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if (state==null) {
            String fromReader=WebAddress.absolute(getIntent().getStringExtra(EXTRA_EDIT));
            if(fromReader!=null){
                showLibrary();
                io.execute(()->{
                    Bookmarks.Row row=null;
                    try{row=Bookmarks.get(this).forUrl(fromReader);}catch(RuntimeException unavailable){ }
                    final Bookmarks.Row result=row;
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing()||page!=LIBRARY)return;
                        if(result==null){Toast.makeText(this,"收藏已变更",Toast.LENGTH_SHORT).show();finish();return;}
                        editorOrigin=LIBRARY;
                        edit(result.id,result.revision,new String[]{result.url,result.title,result.folder,result.tags,result.note});
                    });
                });
            } else if (getIntent().getBooleanExtra(EXTRA_MANAGE,false)) {
                showLibrary();
            } else {
                showStart();
                if ("address".equals(getIntent().getStringExtra("startAction"))) {
                    addressControl.requestInput();
                }
            }
            return;
        }
        draftAddress=state.getString("address","");
        query=state.getString("query","");selectedFolder=state.getString("folder","");
        resultLimit=state.getInt("limit",BATCH);
        homeScroll=state.getInt("homeScroll");
        libraryScroll=state.getInt("libraryScroll");
        int previous=state.getInt("page");
        if (previous==EDIT && state.getStringArray("form")!=null) {
            editorOrigin=state.getInt("origin",LIBRARY);
            edit(state.getLong("id"),state.getString("revision",""),state.getStringArray("form"));
            String[] original=state.getStringArray("initial");
            if(original!=null) initialForm=original;
        } else if(previous==LIBRARY) showLibrary(); else showStart();
    }

    private void begin(int mode,String title,Runnable back) {
        boolean transition=screenRoot!=null&&page!=mode;
        handler.removeCallbacks(search);
        queryGeneration++;
        page=mode;
        folderControls=null;searchControl=null;rows=null;
        if(mode!=START)addressControl=null;
        if(mode!=EDIT)editor=null;
        screenRoot=new FrameLayout(this);LinearLayout root=Ui.column(this);screenRoot.addView(root,new FrameLayout.LayoutParams(-1,-1));
        KnowledgeHeaderCompose header=new KnowledgeHeaderCompose(this,title,false,0,value->{},value->{});
        root.addView(header.getView(),new LinearLayout.LayoutParams(-1,-2));body=Ui.contentScroll(this,root);scrollLayer=root.getChildAt(root.getChildCount()-1);if(mode==LIBRARY)Ui.pad(body,18,14,18,104);Ui.window(this,screenRoot,transition);
        body.setFocusableInTouchMode(true);body.requestFocus();
    }

    private void showStart() {
        begin(START,"打开网页",this::finish);
        addressControl=new WebStartCompose(this,draftAddress,this::openTyped);Ui.add(body,addressControl.getView(),0);
    }

    private void updateOpeningHint(){
        if(addressControl!=null)addressControl.updateTabs();
    }

    private static TextWatcher watch(Runnable change) {
        return new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){change.run();}
            @Override public void afterTextChanged(Editable e){}
        };
    }

    private void searchBookmarks(String term){
        rememberPosition();hideKeyboard();selectedFolder="";query=term.trim();resultLimit=BATCH;libraryScroll=0;showLibrary();
    }

    private void openTyped(){
        String raw=addressControl.value().trim();
        if(raw.isEmpty()){addressControl.invalid("请输入网址");return;}
        String url=WebAddress.input(raw);
        if(url==null){addressControl.invalid("请输入有效的网页地址，例如 example.org");return;}
        open(url);
    }

    private void open(String url) {
        rememberPosition();
        hideKeyboard();
        WebOpener.open(this,url,savedInReader);
    }

    private void showLibrary() {
        begin(LIBRARY,"管理收藏",this::onBackPressed);
        FloatingAdd.attach(this,screenRoot,scrollLayer,"添加收藏",v->newBookmark(LIBRARY));
        searchControl=new KnowledgeSearchCompose(this,query,value->{query=value;libraryScroll=0;resultLimit=BATCH;queryGeneration++;handler.removeCallbacks(search);handler.postDelayed(search,140);},()->{hideKeyboard();refresh();},"搜索标题、网址或笔记","搜索收藏");
        Ui.add(body,searchControl.getView(),0);
        folderControls=new KnowledgeFoldersCompose(this,value->{selectedFolder=value;libraryScroll=0;resultLimit=BATCH;refresh();});Ui.add(body,folderControls.getView(),11);
        rows=Ui.column(this);Ui.add(body,rows,6);
        refresh();
    }

    @Override protected void onResume(){super.onResume();foreground=true;updateOpeningHint();refresh();}
    @Override protected void onPause(){foreground=false;super.onPause();}

    private void refresh() {
        if(page==EDIT||rows==null)return;
        int token=++queryGeneration, mode=page, limit=mode==START?8:resultLimit;
        String term=mode==START?"":query, folder=mode==START?"":selectedFolder;
        io.execute(()->{
            try {
                Bookmarks bookmarks=Bookmarks.get(this);
                List<String> folders=mode==LIBRARY?bookmarks.folders():java.util.Collections.emptyList();
                String current=folders.contains(folder)?folder:"";
                List<Bookmarks.Row> result=bookmarks.rows(term,current,limit+1);
                boolean more=result.size()>limit;
                if(more)result.remove(result.size()-1);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||token!=queryGeneration)return;
                    if(mode==LIBRARY){selectedFolder=current;renderFilters(folders);}
                    rows.removeAllViews();
                    if(result.isEmpty()) renderEmpty(mode);
                    else if(mode==START) renderTiles(result);
                    else renderRows(result,more);
                    ScrollView scroller=scroll();
                    int y=mode==START?homeScroll:libraryScroll;
                    if(scroller!=null) scroller.post(()->{if(token==queryGeneration)scroller.scrollTo(0,y);});
                });
            } catch(RuntimeException failure) {
                runOnUiThread(()->{
                    if(isDestroyed()||token!=queryGeneration)return;
                    rows.removeAllViews();
                    Ui.add(rows,KnowledgeMessagesCompose.create(this,"","暂时无法读取收藏","重试",this::refresh),8);
                });
            }
        });
    }

    private void renderFilters(List<String> folders) {
        if(folderControls!=null)folderControls.update(folders,selectedFolder);
    }

    private void renderEmpty(int mode) {
        if(mode==START){WebBookmarksCompose.attachTiles(this,rows,java.util.Collections.emptyList(),index->{},()->newBookmark(START));return;}
        boolean filtered=!query.trim().isEmpty()||!selectedFolder.isEmpty();
        Ui.add(rows,KnowledgeMessagesCompose.create(this,filtered?"没有找到匹配的收藏":"还没有收藏网页",
            filtered?"试试站点名称、域名或笔记里的词。":"添加网址，保存到知识库。",
            filtered?"清空筛选":"添加收藏",()->{if(filtered){selectedFolder="";searchControl.setText("");refresh();}else newBookmark(LIBRARY);}),18);
    }

    private void renderTiles(List<Bookmarks.Row> result) {
        List<Bookmarks.Row> shown=new ArrayList<>(result);
        WebBookmarksCompose.attachTiles(this,rows,shown,index->open(shown.get(index).url),()->newBookmark(START));
    }

    private void renderRows(List<Bookmarks.Row> result,boolean more) {
        Map<String,List<Bookmarks.Row>> grouped=new LinkedHashMap<>();
        for(Bookmarks.Row item:result)grouped.computeIfAbsent(item.folder,k->new ArrayList<>()).add(item);
        List<Bookmarks.Row> shown=new ArrayList<>();for(List<Bookmarks.Row> group:grouped.values())shown.addAll(group);
        WebBookmarksCompose.attach(this,rows,shown,more,index->open(shown.get(index).url),index->{
            Bookmarks.Row item=shown.get(index);rememberPosition();editorOrigin=LIBRARY;
            edit(item.id,item.revision,new String[]{item.url,item.title,item.folder,item.tags,item.note});
        },()->{rememberPosition();resultLimit+=BATCH;refresh();});
    }

    private void newBookmark(int from){
        rememberPosition();editorOrigin=from;
        edit(0,"",new String[]{from==START?draftAddress:"","",from==LIBRARY&&!selectedFolder.isEmpty()?selectedFolder:"常用网页","",""});
    }

    private void edit(long id,String rev,String[] values){
        hideKeyboard();
        begin(EDIT,id==0?"添加收藏":"编辑收藏",this::onBackPressed);
        editingId=id;revision=rev;initialForm=values.clone();
        String[] draft={values[1],values[0],values[4],values[2],values[3]};
        editor=new KnowledgeEditorCompose(this,true,draft,id!=0,false,this::saveEditor,()->
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("移除这条收藏？").setMessage("收藏及其中的笔记将从此设备移除。")
                .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->persist(true))));
        Ui.add(body,editor.getView(),0);
    }
    private String[] form(){
        String[] v=editor.form();return new String[]{v[1],v[0],v[3],v[4],v[2]};
    }
    private void saveEditor(){
        if(WebAddress.input(form()[0])==null){editor.invalidUrl();return;}
        persist(false);
    }
    private void persist(boolean delete){
        if(busy)return;
        busy=true;editor.setBusy(true);
        String[] fields=form();
        long id=editingId;String rev=revision;
        io.execute(()->{
            String problem=null;
            try{
                Bookmarks db=Bookmarks.get(this);
                if(delete){if(!db.remove(id,rev))problem="收藏已变更，请重新打开";}
                else db.save(id,rev,fields[0],fields[1],fields[2],fields[3],fields[4]);
            } catch(IllegalArgumentException | IllegalStateException invalid){
                problem=invalid.getMessage();
            } catch(RuntimeException unavailable){problem="存储暂不可用，请重试";}
            final String message=problem;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                busy=false;if(editor!=null)editor.setBusy(false);
                if(message!=null){if(editor!=null)editor.setMessage(message);return;}
                Toast.makeText(this,delete?"已移除收藏":"收藏已保存",Toast.LENGTH_SHORT).show();leaveEditor();
            });
        });
    }

    private void leaveEditor(){
        hideKeyboard();
        if(getIntent().hasExtra(EXTRA_EDIT)){finish();return;}
        if(editorOrigin==START){showStart();refresh();}else showLibrary();
    }

    @Override public void onBackPressed(){
        if(busy)return;
        if(page==EDIT){
            if(!java.util.Arrays.equals(initialForm,form())){
                GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null)
                        .setPositiveButton("放弃",(d,w)->leaveEditor()));
            }else leaveEditor();
        }else if(page==LIBRARY&&!getIntent().getBooleanExtra(EXTRA_MANAGE,false)){hideKeyboard();showStart();refresh();}
        else super.onBackPressed();
    }

    private void rememberPosition(){
        ScrollView view=scroll();
        if(page==START&&addressControl!=null){draftAddress=addressControl.value();if(view!=null)homeScroll=view.getScrollY();}
        if(page==LIBRARY&&view!=null)libraryScroll=view.getScrollY();
    }

    private ScrollView scroll(){
        View node=body;
        while(node!=null){if(node instanceof ScrollView)return (ScrollView)node;
            node=node.getParent() instanceof View?(View)node.getParent():null;}
        return null;
    }

    private void hideKeyboard(){
        View focus=getCurrentFocus();
        if(focus!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(),0);
    }

    private int dp(int size){return Ui.dp(this,size);}

    @Override protected void onSaveInstanceState(Bundle state){
        rememberPosition();
        state.putInt("page",page);state.putInt("origin",editorOrigin);state.putInt("limit",resultLimit);
        state.putString("address",draftAddress);state.putString("query",query);state.putString("folder",selectedFolder);
        state.putInt("homeScroll",homeScroll);state.putInt("libraryScroll",libraryScroll);
        if(page==EDIT){
            state.putLong("id",editingId);state.putString("revision",revision);
            state.putStringArray("form",form());state.putStringArray("initial",initialForm);
        }
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy(){
        handler.removeCallbacks(search);queryGeneration++;
        io.shutdown();super.onDestroy();
    }
}
