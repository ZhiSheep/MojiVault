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

public final class WebActivity extends Activity {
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
    private EditText address, searchBox, urlField, titleField, folderField, tagsField, noteField;
    private LinearLayout body, rows, bar, filters;

    private TextView error;
    private View save;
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
                    address.requestFocus();
                    address.post(()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                            .showSoftInput(address,InputMethodManager.SHOW_IMPLICIT));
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
        handler.removeCallbacks(search);
        queryGeneration++;
        page=mode;
        filters=null;rows=null;
        LinearLayout root=Ui.column(this);
        bar=Ui.row(this);Ui.pad(bar,10,4,16,4);bar.setMinimumHeight(dp(63));
        View previous=WebViews.action(this,R.drawable.web_back,"返回",Ui.fg(this),Ui.raised(this),back);
        bar.addView(previous,new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView heading=Ui.label(this,title,mode==START?32:24,true);heading.setAccessibilityHeading(true);
        heading.setLetterSpacing(-.025f);Ui.pad(heading,10,0,3,0);
        bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);body=Ui.contentScroll(this,root);Ui.window(this,root);
        body.setFocusableInTouchMode(true);body.requestFocus();
    }

    private void showStart() {
        begin(START,"网页",this::finish);
        bar.addView(WebViews.pill(this,R.drawable.web_bookmark,"管理收藏",()->{rememberPosition();showLibrary();}));
        address=Ui.field(this,"输入网址或搜索收藏");address.setContentDescription("网址");
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8192)});
        address.setText(draftAddress);Ui.add(body,WebViews.field(this,address,R.drawable.web_globe,this::openTyped),4);
        address.setOnEditorActionListener((v,id,event)->{
            if(id==EditorInfo.IME_ACTION_GO || event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER
                    &&event.getAction()==KeyEvent.ACTION_DOWN){openTyped();return true;}return false;
        });
        TextView choice=Ui.label(this,"搜索收藏",14,true);choice.setTextColor(Ui.accent(this));
        Ui.pad(choice,12,8,12,8);choice.setGravity(Gravity.CENTER_VERTICAL);choice.setMinimumHeight(dp(42));
        Ui.interactive(choice,Color.TRANSPARENT,15);choice.setOnClickListener(v->searchBookmarks(address.getText().toString()));
        Ui.add(body,choice,2);
        Runnable syncChoice=()->{
            boolean show=address.hasFocus()&&address.length()>0;
            choice.setVisibility(show?View.VISIBLE:View.GONE);
            if(show){String value=address.getText().toString().trim();if(value.length()>35)value=value.substring(0,35)+"…";choice.setText("在收藏中搜索  “"+value+"”");}
        };
        android.view.View.OnFocusChangeListener border=address.getOnFocusChangeListener();
        address.setOnFocusChangeListener((v,f)->{if(border!=null)border.onFocusChange(v,f);syncChoice.run();});
        address.addTextChangedListener(watch(syncChoice));syncChoice.run();
        TextView section=Ui.label(this,"常用网页",17,true);section.setAccessibilityHeading(true);Ui.add(body,section,25);
        rows=Ui.column(this);Ui.add(body,rows,10);
        Ui.add(body,WebViews.feature(this,()->open(WebViews.EARTHRISE)),24);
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
        String raw=address.getText().toString().trim();
        if(raw.isEmpty()){address.setError("请输入网址或收藏关键词");address.requestFocus();return;}
        String url=WebAddress.input(raw);
        if(url==null&&!raw.contains("://")&&!raw.contains("/")&&!raw.contains(":")){searchBookmarks(raw);return;}
        if(url==null){address.setError("请输入有效的网页地址，例如 example.org");address.requestFocus();return;}
        address.setError(null);open(url);
    }

    private void open(String url) {
        rememberPosition();
        hideKeyboard();
        Intent reader=new Intent(this,ReaderActivity.class)
                .putExtra(ReaderActivity.EXTRA_URL,url).putExtra(ReaderActivity.EXTRA_COLOR,Ui.bg(this))
                .putExtra(ReaderActivity.EXTRA_PALETTE,new int[]{Ui.surface(this),Ui.fg(this),Ui.mutedColor(this),Ui.accent(this)})
                .putExtra(ReaderActivity.EXTRA_STYLE,Ui.style(this))
                .putExtra(ReaderActivity.EXTRA_SAVED,savedInReader);
        startActivity(reader);
    }

    private void showLibrary() {
        begin(LIBRARY,"管理收藏",this::onBackPressed);
        bar.addView(WebViews.action(this,R.drawable.web_plus,"添加收藏",Ui.fg(this),Ui.raised(this),()->newBookmark(LIBRARY)),new LinearLayout.LayoutParams(dp(44),dp(44)));
        searchBox=Ui.field(this,"搜索标题、网址或笔记");searchBox.setContentDescription("搜索收藏");
        searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);searchBox.setText(query);
        Ui.add(body,WebViews.field(this,searchBox,R.drawable.web_search,null),0);
        searchBox.addTextChangedListener(watch(()->{
            query=searchBox.getText().toString();libraryScroll=0;resultLimit=BATCH;queryGeneration++;
            handler.removeCallbacks(search);handler.postDelayed(search,140);
        }));
        searchBox.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){hideKeyboard();refresh();return true;}return false;});
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        filters=Ui.row(this);strip.addView(filters);Ui.add(body,strip,11);
        rows=Ui.column(this);Ui.add(body,rows,6);
        refresh();
    }

    @Override protected void onResume(){super.onResume();foreground=true;refresh();}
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
                    Ui.add(rows,Ui.muted(this,"暂时无法读取收藏"),8);
                    Ui.add(rows,Ui.button(this,"重试",false,this::refresh),6);
                });
            }
        });
    }

    private void renderFilters(List<String> folders) {
        filters.removeAllViews();
        if(folders.isEmpty())return;
        java.util.ArrayList<String> all=new java.util.ArrayList<>();all.add("");all.addAll(folders);
        for(String name:all){
            boolean selected=name.equals(selectedFolder);
            TextView chip=Ui.label(this,name.isEmpty()?"全部":name,14,selected);
            chip.setGravity(Gravity.CENTER);Ui.pad(chip,13,6,13,6);chip.setMinimumHeight(dp(42));
            Ui.interactive(chip,selected?Ui.surface(this):Color.TRANSPARENT,24);
            chip.setSelected(selected);chip.setTextColor(selected?Ui.accent(this):Ui.mutedColor(this));
            chip.setOnClickListener(v->{selectedFolder=name;libraryScroll=0;resultLimit=BATCH;refresh();});
            filters.addView(chip);
        }
    }

    private void renderEmpty(int mode) {
        if(mode==START){
            LinearLayout line=Ui.row(this);line.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            line.addView(addTile());
            TextView guide=Ui.muted(this,"把常看的网页放在这里。");Ui.pad(guide,12,0,4,0);
            line.addView(guide,new LinearLayout.LayoutParams(0,-2,1));Ui.add(rows,line,0);return;
        }
        boolean filtered=!query.trim().isEmpty()||!selectedFolder.isEmpty();
        LinearLayout panel=Ui.column(this);panel.setGravity(Gravity.CENTER);Ui.pad(panel,16,18,16,16);
        panel.addView(WebViews.icon(this,R.drawable.web_bookmark,Ui.mutedColor(this)),new LinearLayout.LayoutParams(dp(29),dp(29)));
        TextView heading=Ui.label(this,filtered?"没有找到匹配的收藏":"还没有收藏网页",18,true);heading.setGravity(Gravity.CENTER);Ui.add(panel,heading,10);
        TextView hint=Ui.muted(this,filtered?"试试站点名称、域名或笔记里的词。":"浏览网页时，点书签图标即可保存。");hint.setGravity(Gravity.CENTER);Ui.add(panel,hint,5);
        LinearLayout action=WebViews.pill(this,filtered?R.drawable.web_close:R.drawable.web_plus,filtered?"清空筛选":"添加收藏",()->{
            if(filtered){selectedFolder="";searchBox.setText("");refresh();}else newBookmark(LIBRARY);});
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-2,-2);ap.topMargin=dp(14);panel.addView(action,ap);
        Ui.add(rows,panel,14);
    }

    private LinearLayout addTile(){
        LinearLayout tile=Ui.column(this);tile.setGravity(Gravity.CENTER);Ui.pad(tile,5,2,5,3);
        Ui.interactive(tile,Color.TRANSPARENT,16);tile.setContentDescription("添加常用网页");
        View plus=WebViews.icon(this,R.drawable.web_plus,Ui.accent(this));plus.setBackground(Glass.surface(this,Ui.surface(this),16));Ui.pad(plus,14,14,14,14);
        tile.addView(plus,new LinearLayout.LayoutParams(dp(51),dp(51)));
        TextView label=Ui.label(this,"添加收藏",13,false);label.setGravity(Gravity.CENTER);Ui.add(tile,label,6);
        tile.setOnClickListener(v->newBookmark(START));return tile;
    }

    private void renderTiles(List<Bookmarks.Row> result) {
        int width=getResources().getConfiguration().screenWidthDp;
        int columns=width>=650?6:width>=330?4:3;
        int total=result.size()+(result.size()<8?1:0);
        for(int i=0;i<total;i+=columns){
            LinearLayout line=Ui.row(this);
            for(int j=0;j<columns;j++){
                int idx=i+j;LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,-2,1);
                if(idx>=total){line.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));continue;}
                if(idx==result.size()){line.addView(addTile(),slot);continue;}
                Bookmarks.Row item=result.get(idx);LinearLayout tile=Ui.column(this);
                tile.setGravity(Gravity.CENTER);Ui.pad(tile,3,2,3,3);Ui.interactive(tile,Color.TRANSPARENT,16);
                tile.addView(WebMarks.badge(this,item.url,27),new LinearLayout.LayoutParams(dp(51),dp(51)));
                TextView title=WebViews.single(this,item.title,13,false);title.setGravity(Gravity.CENTER);Ui.add(tile,title,6);
                tile.setContentDescription(item.title+"，"+WebAddress.origin(item.url));tile.setOnClickListener(v->open(item.url));
                line.addView(tile,slot);
            }
            Ui.add(rows,line,i==0?0:11);
        }
    }

    private void renderRows(List<Bookmarks.Row> result,boolean more) {
        Map<String,List<Bookmarks.Row>> groups=new LinkedHashMap<>();
        for(Bookmarks.Row row:result)groups.computeIfAbsent(row.folder,k->new ArrayList<>()).add(row);
        for(Map.Entry<String,List<Bookmarks.Row>> group:groups.entrySet()){
            Ui.add(rows,Ui.muted(this,group.getKey()),10);
            LinearLayout card=Ui.card(this);Ui.pad(card,8,3,6,3);
            for(Bookmarks.Row item:group.getValue()){
                LinearLayout line=Ui.row(this);
                View mark=WebMarks.badge(this,item.url,21);LinearLayout.LayoutParams markSize=new LinearLayout.LayoutParams(dp(40),dp(40));markSize.setMarginStart(dp(5));markSize.setMarginEnd(dp(9));line.addView(mark,markSize);mark.setOnClickListener(v->open(item.url));
                LinearLayout link=Ui.column(this);
                link.setMinimumHeight(dp(56));link.setPadding(dp(2),dp(7),dp(4),dp(7));
                link.setGravity(Gravity.CENTER_VERTICAL);link.setFocusable(true);
                TextView title=Ui.label(this,item.title,16,true);
                title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);
                link.addView(title);
                String metadata=WebAddress.origin(item.url)+(item.tags.isEmpty()?"":" · "+item.tags);
                TextView detail=Ui.muted(this,metadata);detail.setSingleLine();detail.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                link.addView(detail);
                if(!item.note.isEmpty()){
                    TextView note=Ui.muted(this,item.note);note.setMaxLines(2);note.setEllipsize(TextUtils.TruncateAt.END);
                    link.addView(note);
                }
                link.setOnClickListener(v->open(item.url));
                line.addView(link,new LinearLayout.LayoutParams(0,-2,1));
                View editButton=WebViews.action(this,R.drawable.web_edit,"编辑 "+item.title,Ui.mutedColor(this),Color.TRANSPARENT,()->{
                    rememberPosition();editorOrigin=LIBRARY;
                    edit(item.id,item.revision,new String[]{item.url,item.title,item.folder,item.tags,item.note});
                });
                editButton.setContentDescription("编辑 "+item.title);
                line.addView(editButton,new LinearLayout.LayoutParams(dp(44),dp(44)));Ui.add(card,line,2);
            }
            Ui.add(rows,card,5);
        }
        if(more)Ui.add(rows,Ui.button(this,"显示更多",false,()->{
            rememberPosition();resultLimit+=BATCH;refresh();
        }),8);
    }

    private void newBookmark(int from){
        rememberPosition();editorOrigin=from;
        edit(0,"",new String[]{from==START?draftAddress:"","",from==LIBRARY&&!selectedFolder.isEmpty()?selectedFolder:"常用网页","",""});
    }

    private void edit(long id,String rev,String[] values){
        hideKeyboard();
        begin(EDIT,id==0?"添加收藏":"编辑收藏",this::onBackPressed);
        editingId=id;revision=rev;initialForm=values.clone();
        urlField=formField("网址","https://",values[0],8192,false);
        urlField.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        titleField=formField("标题","留空时使用网站域名",values[1],160,false);
        folderField=formField("收藏夹","常用网页",values[2],80,false);
        tagsField=formField("标签","用逗号分隔",values[3],240,false);
        noteField=formField("笔记","写下想保留的内容",values[4],14000,true);
        error=Ui.muted(this,"");error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.add(body,error,8);
        save=Ui.button(this,"保存",true,this::saveEditor);save.setContentDescription("保存收藏");
        bar.addView(save);
        if(id!=0)Ui.add(body,Ui.button(this,"移除收藏",false,()->GlassDialogs.show(GlassDialogs.builder(this)
                .setTitle("移除这条收藏？").setMessage("收藏及其中的笔记将从此设备移除。")
                .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->persist(true)))),8);
    }

    private EditText formField(String label,String hint,String value,int max,boolean multiline){
        TextView text=Ui.label(this,label,14,true);Ui.add(body,text,12);
        EditText input=Ui.field(this,hint);input.setId(View.generateViewId());text.setLabelFor(input.getId());
        input.setContentDescription(label);input.setSingleLine(!multiline);
        if(multiline){input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            input.setMinLines(3);input.setMaxLines(8);input.setGravity(Gravity.TOP|Gravity.START);}
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});input.setText(value);
        Ui.add(body,input,4);return input;
    }

    private String[] form(){
        return new String[]{urlField.getText().toString(),titleField.getText().toString(),folderField.getText().toString(),
                tagsField.getText().toString(),noteField.getText().toString()};
    }

    private void saveEditor(){
        if(WebAddress.input(urlField.getText().toString())==null){
            urlField.setError("请输入有效的网页地址");urlField.requestFocus();return;
        }
        persist(false);
    }

    private void persist(boolean delete){
        if(busy)return;
        busy=true;save.setEnabled(false);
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
                busy=false;save.setEnabled(true);
                if(message!=null){error.setText(message);error.setVisibility(View.VISIBLE);return;}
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
        if(page==START&&address!=null){draftAddress=address.getText().toString();if(view!=null)homeScroll=view.getScrollY();}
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
