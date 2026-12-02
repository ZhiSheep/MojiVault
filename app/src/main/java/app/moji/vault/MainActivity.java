package app.moji.vault;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends MojiActivity {
    private static final String[][] NAV={{"home","home","首页"},{"tools","grid","工具"},{"settings","settings","设置"}};
    private static final int TOOL_COUNT=5;
    private static final String[][] COMMANDS={
        {"vault","密码库","账号与历史版本","账号 账户 主密码 vault"},
        {"inbox","通知助手","统计与通知记录","消息 统计 广告 推广 通知"},
        {"web","知识库","笔记与网页记录","网页 浏览 网站 网址 收藏 知识 笔记"},
        {"config","配置中心","规则文件与 AI 规范","AI JSON 规则 配置 导入 导出"},
        {"time","时间记录","日期与倒计时","日期 到期 会员 纪念日 倒计时 时间"},
        {"history","查找历史密码","按服务、时间或密码线索查找","版本 相似 模糊 历史"},
        {"scan","从截图保存账号","识别图片中的账号与密码","截图 图片 导入 OCR"},
        {"palette","主题外观","选择颜色与界面风格","主题 样式 外观"},
        {"shield","密码库验证","选择进入密码库的方式","安全 验证 解锁 主密码 免密"},
        {"backup","加密备份","WebDAV 与本地文件","备份 恢复 网盘 webdav"}
    };
    private String page="home";
    private int lastTheme,lastStyle;
    private int previousTab=-1;
    private boolean previewVault,animateTabContent,foreground;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private TextView count,sources,webCaption,webCount,timeName,timeCaption,timeNumber,timeUnit,timeHeading,timeCredit;
    private ToolIcon timeIcon;
    private ImageView timeBackground;
    private View timeScrim;
    private volatile int backdropRevision,noticeRevision,timeRevision,knowledgeRevision;
    private final Runnable backdropChanged=this::loadTimeBackground;
    private String noticeDestination="inbox",timeDestination="time",webDestination="web";
    private View statsCard,timeCard,webCard;
    private EditText query;
    private LinearLayout results,homeBody;
    private volatile int searchRevision;
    private LocalDate noticeDay;
    private final Runnable lookup=this::updateSearch;
    private final Runnable notificationChanged=this::refreshNotifications;
    private final Runnable dateChanged=()->{if(!LocalDate.now().equals(noticeDay))refreshNotifications();refreshTime();scheduleDateRefresh();};

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null)page=saved.getString("page","home");
        draw();
        if(saved==null)sharedImage(getIntent());
    }
    private void sharedImage(Intent incoming){
        if(incoming==null||!Intent.ACTION_SEND.equals(incoming.getAction())||incoming.getType()==null||!incoming.getType().startsWith("image/"))return;
        Object value=incoming.getParcelableExtra(Intent.EXTRA_STREAM);
        Uri uri=value instanceof Uri?(Uri)value:null;
        if(uri==null&&incoming.getClipData()!=null&&incoming.getClipData().getItemCount()>0)uri=incoming.getClipData().getItemAt(0).getUri();
        if(uri==null||!"content".equals(uri.getScheme()))return;
        Intent to=new Intent(this,VaultActivity.class).setAction(Intent.ACTION_SEND).setType(incoming.getType());
        to.putExtra("startAction","import").putExtra(Intent.EXTRA_STREAM,uri).setClipData(ClipData.newRawUri("image",uri));
        to.addFlags(incoming.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));startActivity(to);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("page",page);}
    @Override protected void onResume(){super.onResume();foreground=true;NotificationStore.watch(notificationChanged);TimeBackdrop.watch(backdropChanged);if(lastTheme!=Ui.theme(this)||lastStyle!=Ui.style(this))draw();loadTimeBackground();refresh();scheduleDateRefresh();if(query!=null&&query.length()>0)updateSearch();}
    @Override protected void onPause(){foreground=false;GlassMenu.dismiss(this);main.removeCallbacks(dateChanged);main.removeCallbacks(lookup);searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;backdropRevision++;NotificationStore.unwatch(notificationChanged);TimeBackdrop.unwatch(backdropChanged);super.onPause();}
    @Override protected void onDestroy(){searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;backdropRevision++;main.removeCallbacks(lookup);main.removeCallbacks(dateChanged);io.shutdownNow();super.onDestroy();}
    private void scheduleDateRefresh(){
        main.removeCallbacks(dateChanged);if(timeName==null)return;long now=System.currentTimeMillis();
        main.postDelayed(dateChanged,60_000-now%60_000+250);
    }
    private void start(Class<?> screen,String action){
        Intent i=new Intent(this,screen);if(action!=null)i.putExtra("startAction",action);startActivity(i);
    }
    private void go(String key){
        switch(key){
            case "home":case "tools":case "settings":case "appearance":route(key);break;
            case "vault": start(VaultActivity.class,null);break;
            case "history":start(VaultActivity.class,"history");break;
            case "scan":start(VaultActivity.class,"import");break;
            case "add":start(VaultActivity.class,"add");break;
            case "web":start(KnowledgeActivity.class,null);break;
            case "address":start(WebActivity.class,"address");break;
            case "bookmarks":start(KnowledgeActivity.class,null);break;
            case "inbox":start(NotificationsActivity.class,null);break;
            case "sources":start(NotificationsActivity.class,"settings");break;
            case "backup":start(BackupActivity.class,null);break;
            case "config":start(ConfigActivity.class,null);break;
            case "time":start(TimeActivity.class,null);break;
            case "timeAdd":start(TimeActivity.class,"add");break;
            case "palette":route("appearance");break;
            case "shield":start(VaultAccessSettingsActivity.class,null);break;
        }
    }
    private int navIndex(String route){
        for(int i=0;i<NAV.length;i++)if(NAV[i][0].equals(route))return i;
        return -1;
    }
    private void route(String next){hideKeyboard();previousTab=navIndex(page);int destination=navIndex(next);animateTabContent=previousTab>=0&&destination>=0&&previousTab!=destination;page=next;draw();refresh();scheduleDateRefresh();}
    private int d(int x){return Ui.dp(this,x);}
    private LinearLayout.LayoutParams lp(int width,int height){return new LinearLayout.LayoutParams(width>=0?d(width):width,height>=0?d(height):height);}
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView small(String text,int size){TextView t=Ui.label(this,text,size,false);t.setTextColor(Ui.mutedColor(this));return t;}
    private ToolIcon glyph(String name,int color,int size){return new ToolIcon(this,name,color,size);}
    private void draw(){
        main.removeCallbacks(lookup);searchRevision++;noticeRevision++;timeRevision++;knowledgeRevision++;backdropRevision++;
        timeBackground=null;timeScrim=null;timeIcon=null;timeHeading=null;timeCredit=null;
        count=null;sources=null;statsCard=null;timeCard=null;webCard=null;timeName=null;timeCaption=null;timeNumber=null;timeUnit=null;query=null;results=null;homeBody=null;
        webCaption=null;webCount=null;noticeDestination="inbox";timeDestination="time";webDestination="web";lastTheme=Ui.theme(this);lastStyle=Ui.style(this);
        if("appearance".equals(page)){appearance();return;}
        FrameLayout root=new FrameLayout(this);
        LinearLayout outer=Ui.column(this);
        root.addView(outer,new FrameLayout.LayoutParams(-1,-1));
        outer.addView(topBar(),lp(-1,50));
        LinearLayout body=Ui.contentScroll(this,outer);
        View scrollLayer=outer.getChildAt(outer.getChildCount()-1);
        Ui.pad(body,17,12,17,100);
        if("home".equals(page))home(body);else if("tools".equals(page))tools(body);else settings(body);
        if(animateTabContent){Motion.enter(body);animateTabContent=false;}
        LinearLayout bottom=dock(scrollLayer);
        boolean minimal=Ui.style(this)==1;FrameLayout.LayoutParams navPosition=new FrameLayout.LayoutParams(minimal?-1:-2,-2,Gravity.BOTTOM|Gravity.LEFT);root.addView(bottom,navPosition);
        FloatingAdd.attach(this,root,scrollLayer,"快捷操作",anchor->quick(anchor,scrollLayer));
        root.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            android.view.WindowInsets insets=view.getRootWindowInsets();boolean keyboard=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
            int desired=keyboard?View.GONE:View.VISIBLE;if(bottom.getVisibility()!=desired)bottom.setVisibility(desired);
            if(!minimal){int usable=r-l-root.getPaddingLeft()-root.getPaddingRight();int left=Math.max(d(8),(usable-d(90)-bottom.getMeasuredWidth())/2);
                FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)bottom.getLayoutParams();if(p.leftMargin!=left){p.leftMargin=left;bottom.setLayoutParams(p);}}
        });
        Ui.window(this,root);
        if("home".equals(page))loadTimeBackground();
    }
    private FrameLayout topBar(){
        FrameLayout bar=new FrameLayout(this);
        TextView title=Ui.label(this,"墨记",17,true);title.setGravity(Gravity.CENTER);
        bar.addView(title,new FrameLayout.LayoutParams(-1,-1));
        addToolbarButton(bar,"images","片刻","片刻：图片和短句",Gravity.START,()->start(InspirationActivity.class,null));
        if("home".equals(page)){
            LinearLayout shortcuts=HeaderChip.group(this);
            HeaderChip.action(shortcuts,"scan","从截图保存账号",()->go("scan"));
            HeaderChip.action(shortcuts,"history","查找历史密码",()->go("history"));
            FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,d(48),Gravity.END|Gravity.CENTER_VERTICAL);p.setMarginEnd(d(14));bar.addView(shortcuts,p);
        }else addToolbarButton(bar,"search","","搜索工具、账号或笔记",Gravity.END,this::openSearch);
        return bar;
    }
    private void addToolbarButton(FrameLayout bar,String icon,String title,String description,int gravity,Runnable act){
        boolean compact=getResources().getConfiguration().fontScale>=2f;
        LinearLayout hit=HeaderChip.create(this,icon,compact?"":title,false,description);hit.setOnClickListener(v->act.run());
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,d(48),gravity|Gravity.CENTER_VERTICAL);
        p.setMarginStart(d(14));p.setMarginEnd(d(14));bar.addView(hit,p);
    }
    private void openSearch(){
        route("home");EditText target=query;if(target==null)return;
        target.post(()->{if(target!=query||!target.isAttachedToWindow())return;target.requestFocus();InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.showSoftInput(target,InputMethodManager.SHOW_IMPLICIT);});
    }
    private LinearLayout dock(View scrollLayer){
        if(Ui.style(this)==1)return minimalDock(scrollLayer);
        LinearLayout wrap=Ui.row(this);wrap.setGravity(Gravity.CENTER);wrap.setClipChildren(false);wrap.setClipToPadding(false);Ui.pad(wrap,0,4,0,16);
        int cellWidth=d(64),cellHeight=d(54),edge=d(4);
        FrameLayout nav=new FrameLayout(this);nav.setElevation(d(7));
        Glass.dock(nav,scrollLayer,Ui.mix(Ui.surface(this),Ui.raised(this),.27f),36);
        int selectedIndex=navIndex(page);
        View lens=new View(this);
        lens.setBackground(Glass.surface(this,Ui.mix(Ui.tint(this),Ui.accent(this),.16f),29));
        FrameLayout.LayoutParams lensParams=new FrameLayout.LayoutParams(cellWidth,cellHeight,Gravity.LEFT|Gravity.TOP);
        lensParams.leftMargin=edge;lensParams.topMargin=edge;nav.addView(lens,lensParams);
        lens.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int start=previousTab<0?selectedIndex:previousTab;
        lens.setTranslationX(cellWidth*start);
        if(start!=selectedIndex&&android.animation.ValueAnimator.areAnimatorsEnabled()){
            lens.animate().translationX(cellWidth*selectedIndex).setDuration(250)
                .setInterpolator(new android.view.animation.PathInterpolator(.18f,.8f,.25f,1f)).start();
        }else lens.setTranslationX(cellWidth*selectedIndex);
        previousTab=selectedIndex;
        LinearLayout tabs=Ui.row(this);
        FrameLayout.LayoutParams tabsParams=new FrameLayout.LayoutParams(cellWidth*NAV.length,cellHeight,Gravity.LEFT|Gravity.TOP);
        tabsParams.leftMargin=edge;tabsParams.topMargin=edge;nav.addView(tabs,tabsParams);
        for(String[] item:NAV){
            boolean selected=item[0].equals(page);
            LinearLayout cell=Ui.column(this);cell.setGravity(Gravity.CENTER);cell.setSelected(selected);
            cell.setContentDescription(item[2]);Ui.interactive(cell,Color.TRANSPARENT,24);
            cell.setOnClickListener(v->{if(!selected)route(item[0]);});
            cell.addView(glyph(item[1],selected?Ui.accent(this):Ui.mutedColor(this),22),lp(28,28));
            TextView title=Ui.label(this,item[2],11,selected);title.setGravity(Gravity.CENTER);
            title.setTextColor(selected?Ui.accent(this):Ui.mutedColor(this));cell.addView(title,lp(-1,-2));
            tabs.addView(cell,new LinearLayout.LayoutParams(cellWidth,cellHeight));
        }
        wrap.addView(nav,new LinearLayout.LayoutParams(cellWidth*NAV.length+edge*2,cellHeight+edge*2));return wrap;
    }
    private LinearLayout minimalDock(View scrollLayer){
        LinearLayout wrap=Ui.column(this);wrap.setBackgroundColor(Ui.surface(this));View rule=new View(this);rule.setBackgroundColor(Ui.line(this));wrap.addView(rule,new LinearLayout.LayoutParams(-1,d(1)));
        LinearLayout tabs=Ui.row(this);Ui.pad(tabs,8,5,88,7);wrap.addView(tabs);
        for(String[] item:NAV){
            boolean selected=item[0].equals(page);LinearLayout cell=Ui.column(this);cell.setGravity(Gravity.CENTER);cell.setSelected(selected);cell.setContentDescription(item[2]);
            Ui.interactive(cell,selected?Ui.raised(this):Color.TRANSPARENT,15);cell.setOnClickListener(v->{if(!selected)route(item[0]);});
            cell.addView(glyph(item[1],selected?Ui.fg(this):Ui.mutedColor(this),20),lp(26,25));TextView title=Ui.label(this,item[2],10,selected);title.setGravity(Gravity.CENTER);
            title.setTextColor(selected?Ui.fg(this):Ui.mutedColor(this));cell.addView(title,lp(-1,-2));tabs.addView(cell,new LinearLayout.LayoutParams(0,d(50),1));
        }
        return wrap;
    }
    private void quick(View anchor,View scrollLayer){
        new GlassMenu(this,anchor,scrollLayer).title("快捷操作")
            .item("clock","添加日期",()->go("timeAdd"))
            .item("scan","从截图保存账号",()->go("scan"))
            .item("key-round","手动添加账号",()->go("add"))
            .item("globe","打开网址",()->go("address")).show();
    }
    private void groupLabel(LinearLayout p,String text){TextView h=Ui.label(this,text,17,true);h.setAccessibilityHeading(true);Ui.add(p,h,20);}
    private void home(LinearLayout body){
        searchBar(body);
        homeBody=Ui.column(this);Ui.add(body,homeBody,0);
        timeSummary(homeBody);
        groupLabel(homeBody,"我的组件");
        widgets(homeBody);
    }
    private void timeSummary(LinearLayout parent){
        FrameLayout frame=new FrameLayout(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                super.onMeasure(widthSpec,heightSpec);
                if(getChildCount()!=3)return;
                int width=getMeasuredWidth(),height=getChildAt(2).getMeasuredHeight();setMeasuredDimension(width,height);
                int exactWidth=View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),exactHeight=View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY);
                getChildAt(0).measure(exactWidth,exactHeight);getChildAt(1).measure(exactWidth,exactHeight);
            }
        };frame.setBackground(Ui.shape(this,Ui.mix(Ui.surface(this),Ui.action(this),.12f),23));frame.setClipToOutline(true);
        timeBackground=new ImageView(this);timeBackground.setScaleType(ImageView.ScaleType.CENTER_CROP);timeBackground.setVisibility(View.GONE);timeBackground.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(timeBackground,new FrameLayout.LayoutParams(-1,-1));
        timeScrim=new View(this);timeScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xae000000,0x99000000,0xc0000000}));timeScrim.setVisibility(View.GONE);timeScrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(timeScrim,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout card=Ui.column(this);timeCard=card;Ui.pad(card,18,16,18,17);
        Ui.interactive(card,Color.TRANSPARENT,23);card.setOnClickListener(v->go(timeDestination));
        LinearLayout top=Ui.row(this);timeIcon=glyph("clock",Ui.accent(this),17);top.addView(timeIcon,lp(21,22));
        timeHeading=Ui.label(this,"时间记录",13,true);Ui.pad(timeHeading,5,0,0,0);top.addView(timeHeading,weight());card.addView(top);
        LinearLayout content=Ui.row(this);content.setBaselineAligned(false);LinearLayout words=Ui.column(this);
        timeName=Ui.label(this,"记录一个重要的日子",18,true);timeName.setMaxLines(2);timeName.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(timeName);
        timeCaption=small("日期、纪念日与倒计时",12);timeCaption.setMaxLines(2);Ui.add(words,timeCaption,6);content.addView(words,weight());
        LinearLayout numbers=Ui.column(this);numbers.setGravity(Gravity.RIGHT);timeNumber=Ui.label(this,"",40,true);timeNumber.setTextColor(Ui.accent(this));numbers.addView(timeNumber);
        timeUnit=small("",11);timeUnit.setGravity(Gravity.RIGHT);numbers.addView(timeUnit);content.addView(numbers);
        Ui.add(card,content,16);
        timeCredit=Ui.label(this,"",11,false);timeCredit.setTextColor(0xffe7e7e7);timeCredit.setSingleLine();timeCredit.setEllipsize(android.text.TextUtils.TruncateAt.END);timeCredit.setVisibility(View.GONE);
        timeCredit.setFocusable(true);Ui.add(card,timeCredit,10);
        frame.addView(card,new FrameLayout.LayoutParams(-1,-2));Ui.add(parent,frame,14);
    }
    private void loadTimeBackground(){
        if(!foreground||timeCard==null||timeBackground==null||io.isShutdown())return;
        int ticket=++backdropRevision;View target=timeCard;
        io.execute(()->{if(ticket!=backdropRevision)return;TimeBackdrop.Picture picture=TimeBackdrop.load(this);
            runOnUiThread(()->{
                if(isDestroyed()||ticket!=backdropRevision||target!=timeCard||timeBackground==null){if(picture!=null)picture.bitmap.recycle();return;}
                boolean present=picture!=null;timeBackground.setVisibility(present?View.VISIBLE:View.GONE);timeScrim.setVisibility(present?View.VISIBLE:View.GONE);
                timeIcon.tint(present?Color.WHITE:Ui.accent(this));timeHeading.setTextColor(present?Color.WHITE:Ui.fg(this));
                timeName.setTextColor(present?Color.WHITE:Ui.fg(this));timeCaption.setTextColor(present?0xffe3e3e3:Ui.mutedColor(this));
                timeNumber.setTextColor(present?Color.WHITE:Ui.accent(this));timeUnit.setTextColor(present?0xffe3e3e3:Ui.mutedColor(this));
                if(present){timeBackground.setImageBitmap(picture.bitmap);timeCredit.setText(picture.credit);timeCredit.setContentDescription("图片来源："+picture.credit);timeCredit.setOnClickListener(v->startActivity(KnowledgeActivity.readerIntent(this,picture.source)));timeCredit.setVisibility(View.VISIBLE);}
                else{timeBackground.setImageDrawable(null);timeCredit.setOnClickListener(null);timeCredit.setVisibility(View.GONE);}
            });});
    }
    private LinearLayout widget(String icon,String title){
        LinearLayout card=Ui.column(this);Ui.pad(card,15,15,15,15);Ui.interactive(card,Ui.surface(this),21);
        LinearLayout header=Ui.row(this);header.addView(glyph(icon,Ui.accent(this),17),lp(20,22));
        TextView label=Ui.label(this,title,13,true);Ui.pad(label,6,0,0,0);header.addView(label,weight());
        card.addView(header);return card;
    }
    private TextView widgetValue(LinearLayout parent,String unit){
        LinearLayout line=Ui.row(this);line.setGravity(Gravity.BOTTOM);TextView value=Ui.label(this,"—",30,true);line.addView(value);
        TextView suffix=small(unit,12);Ui.pad(suffix,5,0,0,4);line.addView(suffix);Ui.add(parent,line,14);return value;
    }
    private void widgets(LinearLayout parent){
        LinearLayout notification=widget("bell","今日通知");statsCard=notification;notification.setOnClickListener(v->go(noticeDestination));
        count=widgetValue(notification,"条");sources=small("正在读取",11);sources.setMaxLines(2);Ui.add(notification,sources,6);
        LinearLayout web=widget("book-open-text","知识库");webCard=web;web.setOnClickListener(v->go(webDestination));
        webCount=widgetValue(web,"个");webCaption=small("正在读取",11);webCaption.setMaxLines(2);Ui.add(web,webCaption,6);
        boolean stack=getResources().getConfiguration().screenWidthDp<340||getResources().getConfiguration().fontScale>=1.3f;
        if(stack){Ui.add(parent,notification,10);Ui.add(parent,web,8);}
        else{LinearLayout row=Ui.row(this);row.setBaselineAligned(false);row.addView(notification,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,-1,1);second.leftMargin=d(8);row.addView(web,second);Ui.add(parent,row,10);}
    }
    private void iconBox(LinearLayout row,String name,int color,int size,int iconSize){
        ToolIcon icon=glyph(name,color,iconSize);if(Ui.style(this)!=1)icon.setBackground(Ui.shape(this,Ui.mix(Ui.surface(this),color,.13f),size/3));row.addView(icon,lp(size,size));
    }
    private void tools(LinearLayout body){
        for(int rowIndex=0;rowIndex<(TOOL_COUNT+1)/2;rowIndex++){
            LinearLayout pair=Ui.row(this);pair.setBaselineAligned(false);
            for(int j=0;j<2;j++){
                int index=rowIndex*2+j;if(index>=TOOL_COUNT){View blank=new View(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,0,1);p.leftMargin=d(8);pair.addView(blank,p);continue;}
                String[] cmd=COMMANDS[index];LinearLayout tile=Ui.column(this);Ui.interactive(tile,Ui.surface(this),24);Ui.pad(tile,16,16,14,16);
                iconBox(tile,cmd[0].equals("inbox")?"bell":cmd[0].equals("time")?"clock":cmd[0].equals("web")?"book-open-text":cmd[0],Ui.accent(this),44,25);tile.addView(new View(this),lp(1,17));
                tile.addView(Ui.label(this,cmd[1],16,true));TextView cap=small(cmd[2],12);Ui.add(tile,cap,5);
                tile.setMinimumHeight(d(136));tile.setOnClickListener(v->go(cmd[0]));boolean paired=rowIndex*2+1<TOOL_COUNT;
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,paired?-1:-2,1);if(j>0)p.leftMargin=d(8);pair.addView(tile,p);
            }
            Ui.add(body,pair,rowIndex==0?15:8);
        }
    }
    private LinearLayout group(LinearLayout parent){LinearLayout l=Ui.column(this);Ui.pad(l,12,3,12,3);l.setBackground(Ui.shape(this,Ui.surface(this),23));Ui.add(parent,l,10);return l;}
    private void item(LinearLayout list,String name,String title,String sub,Runnable act){
        if(list.getChildCount()>0){View rule=new View(this);rule.setBackgroundColor(Ui.line(this));list.addView(rule,new LinearLayout.LayoutParams(-1,1));}
        LinearLayout row=Ui.row(this);Ui.interactive(row,Color.TRANSPARENT,11);Ui.pad(row,2,9,1,9);
        row.setMinimumHeight(d(61));row.setOnClickListener(v->act.run());
        ToolIcon icon=glyph(name,Ui.fg(this),18);if(Ui.style(this)!=1)icon.setBackground(Ui.shape(this,Ui.raised(this),12));row.addView(icon,lp(35,35));
        LinearLayout words=Ui.column(this);Ui.pad(words,11,0,5,0);words.addView(Ui.label(this,title,15,true));
        if(!sub.isEmpty())Ui.add(words,small(sub,12),3);row.addView(words,weight());if(!"home".equals(page))row.addView(glyph("forward",Ui.mutedColor(this),13),lp(19,27));list.addView(row);
    }
    private void settings(LinearLayout body){
        groupLabel(body,"外观与配置");LinearLayout appearance=group(body);
        item(appearance,"palette","主题外观",Ui.STYLES[lastStyle]+" · "+Ui.THEMES[lastTheme],()->go("palette"));item(appearance,"config","配置中心","规则文件与 AI 规范",()->go("config"));
        groupLabel(body,"密码库");LinearLayout vault=group(body);
        item(vault,"shield","进入密码库时验证","选择直接进入或使用主密码",()->go("shield"));
        item(vault,"backup","备份与恢复","WebDAV 网盘与加密文件",()->go("backup"));
        groupLabel(body,"隐私");securitySetting(group(body));
        groupLabel(body,"通知与知识库");LinearLayout mods=group(body);
        item(mods,"bell","通知记录范围","选择应用、记录内容与推广处理",()->go("sources"));
        item(mods,"book-open-text","管理知识库","笔记、网页、文件夹与标签",()->go("bookmarks"));
    }
    private void securitySetting(LinearLayout list){
        LinearLayout row=Ui.row(this);Ui.pad(row,2,10,1,10);Ui.interactive(row,Color.TRANSPARENT,12);row.setFocusable(false);
        ToolIcon icon=glyph("shield",Ui.fg(this),18);icon.setBackground(Ui.shape(this,Ui.raised(this),12));row.addView(icon,lp(35,35));
        LinearLayout words=Ui.column(this);Ui.pad(words,11,0,7,0);words.addView(Ui.label(this,"安全窗口保护",15,true));
        TextView caption=small("",12);caption.setMaxLines(3);Ui.add(words,caption,3);row.addView(words,weight());
        Switch toggle=new Switch(this);toggle.setContentDescription("安全窗口保护");toggle.setChecked(SecurityWindow.enabled(this));
        int[][] states={{android.R.attr.state_checked},{}};
        toggle.setThumbTintList(new ColorStateList(states,new int[]{Ui.onAction(this),Ui.mutedColor(this)}));
        toggle.setTrackTintList(new ColorStateList(states,new int[]{Ui.action(this),Ui.raised(this)}));
        Runnable label=()->caption.setText(toggle.isChecked()?"密码库、截图识别和通知等页面禁止截图与录屏":"允许截图和录屏，最近任务可能显示敏感内容");label.run();
        toggle.setOnCheckedChangeListener((button,checked)->{SecurityWindow.enabled(this,checked);label.run();});
        row.addView(toggle);row.setOnClickListener(v->toggle.setChecked(!toggle.isChecked()));list.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    private void appearance(){
        LinearLayout body=Ui.screen(this,"主题外观",()->route("settings"));
        TextView styles=Ui.label(this,"界面风格",17,true);styles.setAccessibilityHeading(true);Ui.add(body,styles,0);
        String[] descriptions={"柔和层次与玻璃浮层","平面留白、细线与简洁图标"};
        for(int i=0;i<Ui.STYLES.length;i++){
            final int n=i;boolean selected=lastStyle==i;LinearLayout row=Ui.row(this);
            row.setBackground(Ui.outline(this,Ui.surface(this),23,selected?Ui.accent(this):Ui.line(this)));Ui.pad(row,8,7,15,7);
            row.setSelected(selected);row.setContentDescription(Ui.STYLES[i]+(selected?"，已选择":""));row.setFocusable(true);
            row.setOnClickListener(v->{if(!selected){Ui.style(this,n);draw();}});row.addView(new StyleSwatch(this,i==0),lp(73,50));
            LinearLayout words=Ui.column(this);Ui.pad(words,11,0,3,0);words.addView(Ui.label(this,Ui.STYLES[i],16,true));Ui.add(words,small(descriptions[i],12),4);row.addView(words,weight());
            ToolIcon check=glyph(selected?"check":"",selected?Ui.onAction(this):Color.TRANSPARENT,13);
            check.setBackground(Ui.outline(this,selected?Ui.action(this):Ui.surface(this),16,selected?Ui.action(this):Ui.mutedColor(this)));row.addView(check,lp(21,21));Ui.add(body,row,8);
        }
        TextView colors=Ui.label(this,"颜色模式",17,true);colors.setAccessibilityHeading(true);Ui.add(body,colors,22);
        for(int i=0;i<Ui.THEMES.length;i++){
            final int n=i;boolean selected=lastTheme==i;LinearLayout row=Ui.row(this);
            row.setBackground(Ui.outline(this,Ui.surface(this),23,selected?Ui.accent(this):Ui.line(this)));Ui.pad(row,8,7,15,7);
            row.setSelected(selected);row.setFocusable(true);row.setOnClickListener(v->{if(!selected){Ui.theme(this,n);draw();}});
            DashboardArt miniature=new DashboardArt(this,n);row.addView(miniature,lp(73,50));
            LinearLayout words=Ui.column(this);Ui.pad(words,11,0,3,0);words.addView(Ui.label(this,Ui.THEMES[i],16,true));Ui.add(words,small(Ui.DESCRIPTIONS[i],12),4);row.addView(words,weight());
            ToolIcon check=glyph(selected?"check":"",selected?Ui.onAction(this):Color.TRANSPARENT,13);
            check.setBackground(Ui.outline(this,selected?Ui.action(this):Ui.surface(this),16,selected?Ui.action(this):Ui.mutedColor(this)));row.addView(check,lp(21,21));Ui.add(body,row,8);
        }
        LinearLayout previewHeading=Ui.row(this);TextView previewTitle=Ui.label(this,"效果预览",17,true);previewTitle.setAccessibilityHeading(true);
        previewHeading.addView(previewTitle,weight());LinearLayout segments=Ui.row(this);segments.setBackground(Ui.shape(this,Ui.surface(this),15));Ui.pad(segments,3,3,3,3);
        LinearLayout sample=Ui.card(this);previewMode(segments,sample,false);previewMode(segments,sample,true);previewHeading.addView(segments);Ui.add(body,previewHeading,20);
        Ui.add(body,sample,10);paintPreview(sample);
    }
    private void previewMode(LinearLayout segments,LinearLayout sample,boolean vault){
        TextView tab=Ui.label(this,vault?"密码库":"通知",12,true);tab.setGravity(Gravity.CENTER);
        Ui.interactive(tab,previewVault==vault?Ui.tint(this):Color.TRANSPARENT,11);tab.setSelected(previewVault==vault);
        tab.setTextColor(previewVault==vault?Ui.accent(this):Ui.mutedColor(this));Ui.pad(tab,10,5,10,5);tab.setMinimumWidth(d(54));tab.setMinimumHeight(d(40));segments.addView(tab,lp(-2,-2));
        tab.setOnClickListener(v->{if(previewVault==vault)return;previewVault=vault;segments.removeAllViews();previewMode(segments,sample,false);previewMode(segments,sample,true);paintPreview(sample);});
    }
    private void paintPreview(LinearLayout sample){
        sample.removeAllViews();LinearLayout row=Ui.row(this);iconBox(row,previewVault?"vault":"bell",Ui.accent(this),40,20);
        LinearLayout words=Ui.column(this);Ui.pad(words,10,0,0,0);words.addView(Ui.label(this,previewVault?"账号详情":"日历提醒",15,true));
        Ui.add(words,small(previewVault?"密码版本":"今天 14:30",12),3);row.addView(words,weight());
        TextView chip=Ui.label(this,previewVault?"已加密":"已记录",11,true);chip.setTextColor(Ui.accent(this));chip.setBackground(Ui.shape(this,Ui.tint(this),11));Ui.pad(chip,8,5,8,5);row.addView(chip);sample.addView(row);
        View rule=new View(this);rule.setBackgroundColor(Ui.line(this));LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,1);line.topMargin=d(15);sample.addView(rule,line);
        LinearLayout note=Ui.row(this);note.addView(small(previewVault?"当前密码":"记录方式",12),weight());note.addView(Ui.label(this,previewVault?"••••••••":"内容与数量",12,false));Ui.add(sample,note,12);
    }
    private void searchBar(LinearLayout body){
        LinearLayout field=Ui.row(this);field.setMinimumHeight(d(47));Ui.pad(field,14,0,5,0);field.setBackground(Ui.shape(this,Ui.mix(Ui.bg(this),Ui.surface(this),.84f),19));
        field.addView(glyph("search",Ui.mutedColor(this),18),lp(22,24));
        query=Ui.field(this,"搜索工具、账号或笔记");query.setTextSize(14);query.setBackgroundColor(Color.TRANSPARENT);Ui.pad(query,9,0,3,0);
        query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);query.setSingleLine(true);query.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);query.setSaveEnabled(false);query.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setOnClickListener(v->{query.requestFocus();InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.showSoftInput(query,InputMethodManager.SHOW_IMPLICIT);});
        field.addView(query,new LinearLayout.LayoutParams(0,d(47),1));ToolIcon clear=glyph("close",Ui.mutedColor(this),15);clear.setContentDescription("清除搜索");clear.setVisibility(View.GONE);
        Ui.interactive(clear,Color.TRANSPARENT,24);clear.setOnClickListener(v->query.setText(""));field.addView(clear,lp(43,43));
        Ui.add(body,field,13);results=group(body);results.setVisibility(View.GONE);
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                searchRevision++;main.removeCallbacks(lookup);clear.setVisibility(s.length()==0?View.GONE:View.VISIBLE);main.postDelayed(lookup,100);
            } public void afterTextChanged(Editable e){}
        });
        query.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){updateSearch();hideKeyboard();return true;}return false;});
    }
    private void updateSearch(){
        if(query==null||results==null||homeBody==null)return;
        final String term=query.getText().toString().trim();results.removeAllViews();
        results.setVisibility(term.isEmpty()?View.GONE:View.VISIBLE);homeBody.setVisibility(term.isEmpty()?View.VISIBLE:View.GONE);
        if(term.isEmpty())return;
        String lower=term.toLowerCase(Locale.ROOT);
        for(String[] cmd:COMMANDS)if((cmd[1]+cmd[2]+cmd[3]).toLowerCase(Locale.ROOT).contains(lower))item(results,cmd[0],cmd[1],cmd[2],()->{hideKeyboard();go(cmd[0]);});
        String lookupTerm=term.substring(0,Math.min(256,term.length()));
        item(results,"vault","在密码库中查找","搜索“"+lookupTerm+"”",()->{hideKeyboard();startActivity(new Intent(this,VaultActivity.class).putExtra("startAction","lookup").putExtra("lookupQuery",lookupTerm));});
        int ticket=++searchRevision;io.execute(()->{
            if(ticket!=searchRevision)return;
            try{List<Bookmarks.Row> found=Bookmarks.get(this).rows(lookupTerm,"",8);if(ticket!=searchRevision)return;List<NotesStore.Row> notes=NotesStore.get(this).rows(lookupTerm,"",8);runOnUiThread(()->{
                if(ticket!=searchRevision||results==null||isDestroyed())return;
                for(NotesStore.Row r:notes)item(results,"book-open-text",r.title,"笔记 · "+r.folder,()->{hideKeyboard();startActivity(new Intent(this,KnowledgeActivity.class).putExtra(KnowledgeActivity.EXTRA_OPEN_KIND,"note").putExtra(KnowledgeActivity.EXTRA_OPEN_ID,r.id));});
                for(Bookmarks.Row r:found)item(results,"globe",r.title,"网页 · "+r.folder,()->{hideKeyboard();startActivity(KnowledgeActivity.readerIntent(this,r.url));});
            });}catch(RuntimeException ignored){}
        });
    }
    private void refresh(){refreshNotifications();refreshTime();refreshKnowledge();}
    private void refreshNotifications(){
        if(!foreground||count==null||io.isShutdown())return;
        int ticket=++noticeRevision;LocalDate day=LocalDate.now();noticeDay=day;
        io.execute(()->{
            if(ticket!=noticeRevision)return;
            try{
                NotificationStore.Stats stats=NotificationStore.get(this).stats(day);
                boolean permission=InboxListener.authorized(this);
                int selected=0;
                for(String pkg:NotificationRules.packages(this)){
                    if(!NotificationRules.OFF.equals(NotificationRules.options(this,pkg).mode))selected++;
                }
                String status,action,destination;
                if(!permission){
                    status="通知访问未开启";action="开启通知";destination="sources";
                }else if(selected==0){
                    status="尚未选择记录的应用";action="选择来源";destination="sources";
                }else if(!InboxListener.connected){
                    status="等待通知服务连接";action="查看设置";destination="sources";
                }else{
                    status=stats.apps.size()+" 个应用来源";action="查看统计";destination="inbox";
                }
                String currentStatus=status,currentAction=action,currentDestination=destination;
                runOnUiThread(()->{
                    if(ticket!=noticeRevision||count==null)return;
                    count.setText(String.valueOf(stats.total));sources.setText(currentStatus);noticeDestination=currentDestination;
                    statsCard.setContentDescription("通知概览，"+stats.total+" 条通知，"+currentStatus+"，"+currentAction);
                });
            }catch(RuntimeException problem){
                runOnUiThread(()->{if(ticket==noticeRevision&&sources!=null)sources.setText("统计暂时不可用");});
            }
        });
    }
    private void refreshTime(){
        if(!foreground||timeName==null||io.isShutdown())return;
        int ticket=++timeRevision;LocalDate day=LocalDate.now();
        io.execute(()->{
            if(ticket!=timeRevision)return;
            try{
                List<DateRecords.Row> dates=DateRecords.get(this).all(day);
                java.time.Instant now=java.time.Instant.now(),earliest=null;java.time.ZoneId zone=java.time.ZoneId.systemDefault();
                DateRecords.Row nearest=null;LocalDate nearestDate=null;
                for(DateRecords.Row row:dates){
                    LocalDate due=DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,zone);
                    java.time.Instant boundary=DateMath.boundary(due,row.timeMinute,zone);
                    if(!now.isBefore(boundary))continue;
                    if(earliest==null||boundary.isBefore(earliest)){nearest=row;nearestDate=due;earliest=boundary;}
                }
                DateRecords.Row next=nearest;LocalDate due=nearestDate;java.time.Instant boundary=earliest;
                runOnUiThread(()->{
                    if(ticket!=timeRevision||timeName==null)return;
                    if(next==null){
                        timeName.setText(dates.isEmpty()?"记录一个重要的日子":"暂无进行中的时间");timeCaption.setText(dates.isEmpty()?"日期、纪念日与倒计时":"查看已经过的时间");timeNumber.setText("");timeUnit.setText("");
                        timeDestination=dates.isEmpty()?"timeAdd":"time";timeCard.setContentDescription("时间记录，"+(dates.isEmpty()?"添加记录":"查看历史"));
                    }else{
                        long days=java.time.temporal.ChronoUnit.DAYS.between(day,due);
                        String time=next.timeMinute<0?"":String.format(Locale.ROOT,"  %02d:%02d",next.timeMinute/60,next.timeMinute%60);
                        timeName.setText(next.name);timeCaption.setText(due.format(DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日"))+time+(next.cycle==DateMath.ONCE?"":" · 推算"));
                        if(next.timeMinute>=0&&java.time.Duration.between(now,boundary).toMinutes()<24*60){
                            long minutes=Math.max(1,java.time.Duration.between(now,boundary).toMinutes()+1);
                            timeNumber.setText(Long.toString(minutes<60?minutes:(minutes+59)/60));timeUnit.setText(minutes<60?"分钟后":"小时后");
                        }else{timeNumber.setText(Long.toString(days));timeUnit.setText(days==0?"就是今天":"天后");}
                        timeDestination="time";timeCard.setContentDescription("时间记录，"+next.name+"，"+timeNumber.getText()+timeUnit.getText());
                    }
                });
            }catch(RuntimeException problem){runOnUiThread(()->{if(ticket==timeRevision&&timeCaption!=null){timeCaption.setText("日期暂时不可用");timeDestination="time";}});}
        });
    }
    private void refreshKnowledge(){
        if(!foreground||webCount==null||io.isShutdown())return;
        int ticket=++knowledgeRevision;
        io.execute(()->{
            if(ticket!=knowledgeRevision)return;
            try{int saved=Bookmarks.count(this)+NotesStore.count(this);runOnUiThread(()->{
                if(ticket!=knowledgeRevision||webCount==null)return;
                webCount.setText(String.valueOf(saved));webCaption.setText(saved>0?"查看笔记和网页":"还没有记录");webDestination=saved>0?"bookmarks":"web";
                webCard.setContentDescription("知识库，"+saved+" 条，"+(saved>0?"查看记录":"添加记录"));
            });}catch(RuntimeException problem){runOnUiThread(()->{if(ticket==knowledgeRevision&&webCaption!=null)webCaption.setText("知识库暂时不可用");});}
        });
    }
    private void hideKeyboard(){if(query!=null){InputMethodManager ime=getSystemService(InputMethodManager.class);if(ime!=null)ime.hideSoftInputFromWindow(query.getWindowToken(),0);query.clearFocus();}}
    @Override public void onBackPressed(){
        if(GlassMenu.dismiss(this))return;
        if(query!=null&&query.length()>0){query.setText("");hideKeyboard();}
        else if("appearance".equals(page))route("settings");else if(!"home".equals(page))route("home");else super.onBackPressed();
    }
}
