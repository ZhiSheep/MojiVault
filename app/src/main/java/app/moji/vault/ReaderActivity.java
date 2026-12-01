package app.moji.vault;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The isolated reader never exposes native objects to web content. */
public class ReaderActivity extends Activity {
    static final String EXTRA_URL = "reader.url";
    static final String EXTRA_PALETTE = "reader.palette";
    static final String EXTRA_COLOR = "reader.chrome";
    static final String EXTRA_SAVED = "reader.saved";
    private static final String STATE_URL = "reader.currentUrl";
    private static final String STATE_INTERRUPTED = "reader.rendererInterrupted";
    private static final String STATE_PAGE = "reader.webViewState";
    private static final String STATE_TITLE = "reader.title";
    private static final int PREVIOUS=1, NEXT=2, REFRESH=4, EXTERNAL=5;

    private final ExecutorService bookmarkWriter = Executors.newSingleThreadExecutor();
    private WebView page;
    private String current, pageTitle = "";
    private int chrome, ink, muted, surface, accent;
    private boolean interrupted, condensed;
    private int scrollDistance;
    private FrameLayout bar, content;
    private LinearLayout fullBar;
    private TextView title, domain, compactDomain;
    private ImageButton menuButton, bookmarkButton;
    private String checkedUrl;
    private boolean bookmarked;
    private View notice, changingOrigin;
    private String blockedFrom;
    private ProgressBar progress;
    private ValueAnimator barMotion;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        current = state == null ? null : WebAddress.absolute(state.getString(STATE_URL));
        if (current == null) current = WebAddress.absolute(getIntent().getStringExtra(EXTRA_URL));
        if (current == null) { finish(); return; }
        if (state != null) pageTitle = state.getString(STATE_TITLE,"");
        chrome = getIntent().getIntExtra(EXTRA_COLOR,0xff101113);
        boolean light = ReaderViews.light(chrome);
        ink = light ? 0xff202124 : 0xfff2f4f6;
        muted = light ? 0xff565c65 : 0xffb5bcc6;
        surface = light ? 0xfff1f2f4 : 0xff292c31;
        accent = light ? 0xff3471bd : 0xff96bded;
        int[] palette=getIntent().getIntArrayExtra(EXTRA_PALETTE);
        if(palette!=null&&palette.length==4){surface=palette[0];ink=palette[1];muted=palette[2];accent=palette[3];}

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        buildToolbar(root);
        content = new FrameLayout(this);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        ReaderViews.fit(this,root);
        ReaderViews.chrome(this,root,chrome);
        updateIdentity();
        interrupted = state != null && state.getBoolean(STATE_INTERRUPTED);
        if (interrupted) {
            showRecovery();
        } else {
            Bundle history=state==null?null:state.getBundle(STATE_PAGE);
            openPage(history);
        }
    }

    private int dp(int value){ return ReaderViews.dp(this,value); }

    private void buildToolbar(LinearLayout root){
        bar = new FrameLayout(this);
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(62)));
        fullBar = new LinearLayout(this);
        fullBar.setGravity(Gravity.CENTER_VERTICAL);
        fullBar.setPadding(dp(8),0,dp(8),0);
        bar.addView(fullBar,new FrameLayout.LayoutParams(-1,dp(62),Gravity.BOTTOM));
        ImageButton close=iconButton(R.drawable.reader_close,"关闭网页");
        close.setOnClickListener(v->finish());
        close.setBackground(Glass.control(this,surface,23));
        fullBar.addView(close,new LinearLayout.LayoutParams(dp(46),dp(46)));

        LinearLayout addressChip=new LinearLayout(this);
        addressChip.setGravity(Gravity.CENTER);addressChip.setPadding(dp(9),0,dp(9),0);
        addressChip.setBackground(Glass.surface(this,surface,21));
        LinearLayout.LayoutParams chipSize=new LinearLayout.LayoutParams(0,dp(46),1);
        chipSize.setMarginStart(dp(6));chipSize.setMarginEnd(dp(6));fullBar.addView(addressChip,chipSize);
        android.widget.ImageView globe=WebViews.icon(this,R.drawable.web_globe,muted);
        addressChip.addView(globe,new LinearLayout.LayoutParams(dp(17),dp(17)));
        LinearLayout identity=new LinearLayout(this);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setGravity(Gravity.CENTER);
        identity.setPadding(dp(5),0,dp(5),0);
        title=label(15,ink);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        identity.addView(title,new LinearLayout.LayoutParams(-1,-2));
        domain=label(12,muted);
        domain.setTextDirection(View.TEXT_DIRECTION_LTR);
        domain.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        identity.addView(domain,new LinearLayout.LayoutParams(-1,-2));
        addressChip.addView(identity,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout commands=new LinearLayout(this);commands.setGravity(Gravity.CENTER_VERTICAL);
        commands.setBackground(Glass.surface(this,surface,23));fullBar.addView(commands,new LinearLayout.LayoutParams(-2,dp(46)));
        bookmarkButton=iconButton(R.drawable.web_bookmark,"收藏此页");
        bookmarkButton.setOnClickListener(v->{
            if(bookmarked)startActivity(new Intent(this,WebActivity.class).putExtra(WebActivity.EXTRA_EDIT,current));
            else saveBookmark();
        });
        commands.addView(bookmarkButton,new LinearLayout.LayoutParams(dp(44),dp(46)));
        menuButton=iconButton(R.drawable.reader_more,"网页操作");
        menuButton.setOnClickListener(v->showMenu());
        commands.addView(menuButton,new LinearLayout.LayoutParams(dp(44),dp(46)));

        compactDomain=label(13,ink);
        compactDomain.setTextDirection(View.TEXT_DIRECTION_LTR);
        compactDomain.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        compactDomain.setPadding(dp(14),0,dp(14),0);
        compactDomain.setBackground(Glass.control(this,surface,15));
        compactDomain.setVisibility(View.GONE);
        compactDomain.setOnClickListener(v->setCondensed(false,true));
        FrameLayout.LayoutParams compact=new FrameLayout.LayoutParams(-2,dp(28),Gravity.CENTER);
        compact.setMargins(dp(8),0,dp(8),0);bar.addView(compactDomain,compact);

        FrameLayout rule=new FrameLayout(this);
        rule.setBackgroundColor(ReaderViews.light(chrome)?0x14202b40:0x20e1eafb);
        root.addView(rule,new LinearLayout.LayoutParams(-1,dp(2)));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        progress.setVisibility(View.INVISIBLE);
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        rule.addView(progress,new FrameLayout.LayoutParams(-1,-1));
    }

    private TextView label(float size,int color){
        TextView view=new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }
    private ImageButton iconButton(int image,String description){
        ImageButton button=new ImageButton(this);
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(42,128,128,128)),null,circle));
        button.setImageResource(image);
        button.setImageTintList(ColorStateList.valueOf(ink));
        button.setContentDescription(description);
        button.setTooltipText(description);
        return button;
    }

    private void setCondensed(boolean next, boolean animate){
        if(condensed==next)return;
        condensed=next;
        scrollDistance=0;
        if(barMotion!=null)barMotion.cancel();
        int target=dp(next?32:62);
        compactDomain.setVisibility(next?View.VISIBLE:View.GONE);
        fullBar.setVisibility(next?View.INVISIBLE:View.VISIBLE);
        if(!animate||!ValueAnimator.areAnimatorsEnabled()){
            resizeBar(target); return;
        }
        barMotion=ValueAnimator.ofInt(bar.getHeight(),target);
        barMotion.setDuration(145);
        barMotion.addUpdateListener(a->resizeBar((int)a.getAnimatedValue()));
        barMotion.start();
    }
    private void resizeBar(int height){
        if(bar.getLayoutParams().height==height)return;
        bar.getLayoutParams().height=height;
        bar.requestLayout();
    }
    private void readingScroll(WebView sender,int y,int oldY){
        if(sender!=page||notice!=null)return;
        AccessibilityManager accessibility=(AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        if(accessibility.isTouchExplorationEnabled()||y<=0){setCondensed(false,true);return;}
        if(barMotion!=null&&barMotion.isRunning())return;
        int dy=y-oldY;
        if((condensed&&dy<0)||(!condensed&&dy>0))scrollDistance+=Math.abs(dy);
        else scrollDistance=0;
        if(scrollDistance>=dp(condensed?24:64))setCondensed(!condensed,true);
    }

    private void showMenu(){
        Context theme=new ContextThemeWrapper(this,ReaderViews.light(chrome)?
                android.R.style.Theme_Material_Light:android.R.style.Theme_Material);
        PopupMenu menu=new PopupMenu(theme,menuButton,Gravity.END);
        Menu actions=menu.getMenu();
        if(blockedFrom!=null||(page!=null&&page.canGoBack()))actions.add(0,PREVIOUS,0,"返回上一页");
        if(page!=null&&page.canGoForward())actions.add(0,NEXT,1,"前进");
        actions.add(0,REFRESH,3,"重新加载");
        actions.add(0,EXTERNAL,4,"用系统浏览器打开");
        menu.setOnMenuItemClickListener(item->{
            switch(item.getItemId()){
                case PREVIOUS: onBackPressed(); break;
                case NEXT: if(page!=null&&page.canGoForward())page.goForward(); break;
                case REFRESH: if(page==null)openPage(null);else loadCurrent(true);break;
                case EXTERNAL: external();break;
                default: return false;
            }
            return true;
        });
        menu.show();
    }

    private void saveBookmark(){
        String url=WebAddress.absolute(current);
        if(url==null)return;
        String name=pageTitle.isEmpty()?origin():pageTitle;
        bookmarkWriter.execute(()->{
            boolean ok;
            try { Bookmarks.get(getApplicationContext()).quickSave(url,name); ok=true; }
            catch (RuntimeException problem) { ok=false; }
            final boolean saved=ok;
            if(saved){
                ResultReceiver listener=getIntent().getParcelableExtra(EXTRA_SAVED);
                if(listener!=null)listener.send(0,null);
            }
            runOnUiThread(()->{
                if(!isDestroyed()&&!isFinishing()){
                    if(saved&&url.equals(current)){checkedUrl=null;checkBookmark();}
                    Toast.makeText(this,saved?"已加入收藏":"收藏未保存，请重试",Toast.LENGTH_SHORT).show();
                }
            });
        });
    }
    private void checkBookmark(){
        if(bookmarkButton==null||current.equals(checkedUrl)||isDestroyed()||isFinishing())return;
        String url=current;checkedUrl=url;bookmarked=false;bookmarkButton.setSelected(false);
        bookmarkButton.setImageResource(R.drawable.web_bookmark);bookmarkButton.setContentDescription("收藏此页");bookmarkButton.setTooltipText("收藏此页");
        boolean allowed=!isHttp(url);bookmarkButton.setVisibility(allowed?View.VISIBLE:View.GONE);
        if(!allowed)return;
        bookmarkWriter.execute(()->{
            boolean exists;
            try{exists=Bookmarks.get(getApplicationContext()).forUrl(url)!=null;}catch(RuntimeException failure){return;}
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||!url.equals(checkedUrl))return;
                bookmarked=exists;bookmarkButton.setSelected(exists);
                bookmarkButton.setImageResource(exists?R.drawable.web_bookmark_saved:R.drawable.web_bookmark);
                bookmarkButton.setContentDescription(exists?"编辑此收藏":"收藏此页");bookmarkButton.setTooltipText(bookmarkButton.getContentDescription());
            });
        });
    }

    @Override protected void onResume(){super.onResume();if(current!=null){checkedUrl=null;checkBookmark();}}

    private String origin(){ return URI.create(current).getRawAuthority(); }
    private void updateIdentity(){
        checkBookmark();String host=origin();
        title.setText(pageTitle.isEmpty()?host:pageTitle);
        domain.setVisibility(pageTitle.isEmpty()?View.GONE:View.VISIBLE);
        domain.setText(host);
        compactDomain.setText(host);
        compactDomain.setContentDescription(host+"，展开网页工具栏");
    }

    private void openPage(Bundle history) {
        if(page!=null||isFinishing()||isDestroyed())return;
        interrupted=false;
        clearNotice();
        try {
            MojiApplication.prepareReader();
            page = new WebView(this);
        } catch (RuntimeException | LinkageError unavailable) {
            interrupted = true;
            showRecovery();
            return;
        }
        WebSettings web=page.getSettings();
        web.setJavaScriptEnabled(true);
        web.setDomStorageEnabled(true);
        web.setAllowFileAccess(false);
        web.setAllowContentAccess(false);
        web.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setSupportMultipleWindows(false);
        web.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setMediaPlaybackRequiresUserGesture(true);
        web.setUseWideViewPort(true);
        web.setLoadWithOverviewMode(true);
        web.setBuiltInZoomControls(true);
        web.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page,false);
        page.setOnScrollChangeListener((v,x,y,oldX,oldY)->readingScroll((WebView)v,y,oldY));
        page.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int value){
                if(v!=page)return;
                progress.setProgress(value);
                progress.setVisibility(value<100&&notice==null?View.VISIBLE:View.INVISIBLE);
            }
            @Override public void onReceivedTitle(WebView v,String name){
                if(v!=page||notice!=null||!current.equals(WebAddress.absolute(v.getUrl())))return;
                pageTitle=cleanTitle(name);
                updateIdentity();
            }
        });
        page.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                if(view!=page)return true;
                String next=WebAddress.absolute(request.getUrl().toString());
                if(next==null)return true;
                if(request.isForMainFrame()&&isHttp(next)){
                    String previous=WebAddress.absolute(view.getUrl());
                    blockedFrom=previous!=null&&!isHttp(previous)?previous:null;
                    changeUrl(next);showHttpProblem();return true;
                }
                return false;
            }
            @Override public void onPageStarted(WebView view,String url,Bitmap icon){
                if(view!=page)return;
                String next=WebAddress.absolute(url);
                if(next==null)return;
                blockedFrom=null;
                if(!URI.create(current).getRawAuthority().equalsIgnoreCase(URI.create(next).getRawAuthority()))coverOldOrigin();
                changeUrl(next);
                if(isHttp(next)){view.stopLoading();showHttpProblem();}
                else {
                    clearNotice();
                    progress.setProgress(4);
                    progress.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onPageCommitVisible(WebView view,String url){
                if(view==page&&current.equals(WebAddress.absolute(url)))revealOrigin();
            }
            @Override public void onPageFinished(WebView view,String url){
                if(view==page&&current.equals(WebAddress.absolute(url)))revealOrigin();
            }
            @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload){
                if(v!=page||notice!=null)return;
                String next=WebAddress.absolute(url);
                if(next==null||isHttp(next))return;
                if(!current.equals(next)){
                    if(!URI.create(current).getRawAuthority().equalsIgnoreCase(URI.create(next).getRawAuthority()))pageTitle="";
                    current=next;
                    updateIdentity();
                }
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){
                if(view==page&&request.isForMainFrame()&&current.equals(WebAddress.absolute(request.getUrl().toString())))
                    showProblem("网页未能打开","可重新加载网页，或使用系统浏览器打开。");
            }
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error){
                handler.cancel();
                if(view==page&&current.equals(WebAddress.absolute(error.getUrl())))
                    showProblem("网页证书异常","无法验证网站证书，页面已停止加载。");
            }
            @Override public boolean onRenderProcessGone(WebView crashed,RenderProcessGoneDetail detail){
                if(crashed==page){
                    page=null;
                    interrupted=true;
                    ReaderViews.dispose(crashed);
                    if(!isFinishing()&&!isDestroyed())showRecovery();
                }
                return true;
            }
        });
        content.addView(page,new FrameLayout.LayoutParams(-1,-1));
        WebBackForwardList restored=history==null?null:page.restoreState(history);
        if(restored!=null&&restored.getCurrentItem()!=null){
            String next=WebAddress.absolute(restored.getCurrentItem().getUrl());
            if(next!=null&&!isHttp(next)){current=next;updateIdentity();return;}
        }
        loadCurrent(false);
    }

    private static boolean isHttp(String url){return "http".equalsIgnoreCase(Uri.parse(url).getScheme());}
    private static String cleanTitle(String name){
        if(name==null)return "";
        String text=name.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        return text.length()>160?text.substring(0,160):text;
    }
    private void changeUrl(String next){
        if(!current.equals(next))pageTitle="";
        current=next;
        updateIdentity();
        setCondensed(false,false);
    }
    private void loadCurrent(boolean reload){
        if(page==null)return;
        if(isHttp(current)){showHttpProblem();return;}
        boolean same=current.equals(WebAddress.absolute(page.getUrl()))&&notice==null;
        clearNotice();
        if(reload&&same)page.reload();else page.loadUrl(current);
    }
    // Do not leave a previous site's content interactive beneath a different site's address.
    private void coverOldOrigin(){
        if(changingOrigin!=null)return;
        changingOrigin=new View(this);
        changingOrigin.setBackgroundColor(chrome);
        changingOrigin.setClickable(true);
        content.addView(changingOrigin,new FrameLayout.LayoutParams(-1,-1));
    }
    private void revealOrigin(){
        if(changingOrigin!=null){content.removeView(changingOrigin);changingOrigin=null;}
    }
    private void clearNotice(){
        if(notice!=null){content.removeView(notice);notice=null;}
        if(page!=null)page.setVisibility(View.VISIBLE);
    }
    private void showNotice(View next){
        revealOrigin();
        clearNotice();
        if(page!=null)page.setVisibility(View.INVISIBLE);
        setCondensed(false,false);
        progress.setVisibility(View.INVISIBLE);
        notice=next;
        content.addView(notice,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showRecovery(){
        showNotice(ReaderViews.recovery(this,chrome,"网页显示已中断","可以重新打开此页，也可以返回刚才的位置。",
                "重新打开网页",()->openPage(null),"关闭网页",this::finish));
    }
    private void showHttpProblem(){showProblem("网页使用 HTTP","可以使用系统浏览器查看此地址。");}
    private void showProblem(String heading,String text){
        pageTitle="";updateIdentity();
        showNotice(ReaderViews.recovery(this,chrome,heading,text,
                isHttp(current)?"用系统浏览器打开":"重新加载",isHttp(current)?this::external:()->loadCurrent(true),
                isHttp(current)?"关闭网页":"用系统浏览器打开",isHttp(current)?this::finish:this::external));
    }
    private void external(){
        String url=WebAddress.absolute(current);
        if(url==null)return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(ActivityNotFoundException unavailable){Toast.makeText(this,"设备上没有可用的浏览器",Toast.LENGTH_SHORT).show();}
    }
    @Override public void onBackPressed(){
        if(page!=null&&blockedFrom!=null){
            current=blockedFrom;
            blockedFrom=null;
            pageTitle=cleanTitle(page.getTitle());
            clearNotice();
            updateIdentity();
        } else if(page!=null&&page.canGoBack())page.goBack();
        else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString(STATE_URL,current);
        state.putString(STATE_TITLE,pageTitle);
        state.putBoolean(STATE_INTERRUPTED,interrupted);
        if(page!=null&&!isHttp(current)){
            Bundle history=new Bundle();
            if(page.saveState(history)!=null)state.putBundle(STATE_PAGE,history);
        }
    }
    @Override protected void onDestroy(){
        if(barMotion!=null)barMotion.cancel();
        bookmarkWriter.shutdown();
        if(page!=null){WebView previous=page;page=null;ReaderViews.dispose(previous);}
        super.onDestroy();
    }
}
