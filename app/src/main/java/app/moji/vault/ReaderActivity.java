package app.moji.vault;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import android.view.Gravity;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The isolated reader never exposes native objects to web content. */
public class ReaderActivity extends MojiActivity {
    static final String EXTRA_URL = "reader.url";
    static final String EXTRA_PALETTE = "reader.palette";
    static final String EXTRA_COLOR = "reader.chrome";
    static final String EXTRA_SAVED = "reader.saved";
    static final String EXTRA_STYLE = "reader.style";
    private static final String STATE_URL = "reader.currentUrl";
    private static final String STATE_INTERRUPTED = "reader.rendererInterrupted";
    private static final String STATE_PAGE = "reader.webViewState";
    private static final String STATE_TITLE = "reader.title";

    // flush() can do disk I/O. Keep it off the UI thread and collapse bursts of
    // activity pauses into at most one pending write; the worker exits when idle.
    private static final ThreadPoolExecutor cookieWriter = new ThreadPoolExecutor(
            0,1,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),
            new ThreadPoolExecutor.DiscardPolicy());

    private final ExecutorService bookmarkWriter = Executors.newSingleThreadExecutor();
    private WebView page;
    private String current, pageTitle = "";
    private int chrome, ink, muted, surface, accent;
    private boolean interrupted, condensed;
    private int scrollDistance;
    private FrameLayout content;
    private ReaderBar toolbar;
    private long toolbarTransitionUntil;
    private String checkedUrl;
    private boolean bookmarked;
    private View notice, changingOrigin;
    private String blockedFrom;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.runtimeStyle(getIntent().getIntExtra(EXTRA_STYLE,-1));
        current = state == null ? null : WebAddress.absolute(state.getString(STATE_URL));
        if (current == null) current = WebAddress.absolute(getIntent().getStringExtra(EXTRA_URL));
        if (current == null) { finish(); return; }
        if (state != null) pageTitle = state.getString(STATE_TITLE,"");
        chrome = getIntent().getIntExtra(EXTRA_COLOR,0xff101113);
        boolean light = ReaderViews.light(chrome);
        ink = light ? 0xff202124 : 0xfff2f4f6;
        muted = light ? 0xff565c65 : 0xffb5bcc6;
        surface = light ? 0xfff1f2f4 : 0xff292c31;
        accent = light ? 0xff282828 : 0xffededed;
        int[] palette=getIntent().getIntArrayExtra(EXTRA_PALETTE);
        if(palette!=null&&palette.length==4){surface=palette[0];ink=palette[1];muted=palette[2];accent=palette[3];}

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        toolbar=new ReaderBar(this,surface,ink,muted,accent,chrome,this::finish,
                ()->{if(bookmarked)startActivity(new Intent(this,KnowledgeActivity.class).putExtra(KnowledgeActivity.EXTRA_EDIT_URL,current));else saveBookmark();},
                ()->setCondensed(false,true),this::showMenu);
        root.addView(toolbar.getView(),new LinearLayout.LayoutParams(-1,-2));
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

    private void setCondensed(boolean next, boolean animate){
        if(condensed==next)return;
        condensed=next;scrollDistance=0;
        boolean motion=animate&&ValueAnimator.areAnimatorsEnabled();
        toolbarTransitionUntil=motion?android.os.SystemClock.uptimeMillis()+145:0;
        toolbar.condensed(next,motion);
    }
    private void readingScroll(WebView sender,int y,int oldY){
        if(sender!=page||notice!=null)return;
        AccessibilityManager accessibility=(AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        if(accessibility.isTouchExplorationEnabled()||y<=0){setCondensed(false,true);return;}
        if(android.os.SystemClock.uptimeMillis()<toolbarTransitionUntil)return;
        int dy=y-oldY;
        if((condensed&&dy<0)||(!condensed&&dy>0))scrollDistance+=Math.abs(dy);else scrollDistance=0;
        if(scrollDistance>=dp(condensed?24:64))setCondensed(!condensed,true);
    }
    private void showMenu(){
        // The toolbar spans the reader width, so its right edge anchors the popup
        // under the menu control. A null source deliberately prevents WebView capture.
        GlassMenu menu=new GlassMenu(this,toolbar.getView(),null).palette(chrome,surface,ink,muted);
        if(blockedFrom!=null||(page!=null&&page.canGoBack()))menu.item("history","返回上一页",this::onBackPressed);
        if(page!=null&&page.canGoForward())menu.item("arrow","前进",()->{if(page!=null&&page.canGoForward())page.goForward();});
        menu.item("history","重新加载",()->{if(page==null)openPage(null);else loadCurrent(true);});
        menu.item("globe","用系统浏览器打开",this::external);menu.show();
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
                    Toast.makeText(this,saved?"已加入知识库，再次点击可添加笔记":"保存失败，请重试",Toast.LENGTH_SHORT).show();
                }
            });
        });
    }
    private void checkBookmark(){
        if(toolbar==null||current.equals(checkedUrl)||isDestroyed()||isFinishing())return;
        String url=current;checkedUrl=url;bookmarked=false;
        boolean allowed=!isHttp(url);toolbar.bookmarkState(allowed,false);
        if(!allowed)return;
        bookmarkWriter.execute(()->{
            boolean exists;
            try{exists=Bookmarks.get(getApplicationContext()).forUrl(url)!=null;}catch(RuntimeException failure){return;}
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||!url.equals(checkedUrl))return;
                bookmarked=exists;toolbar.bookmarkState(true,exists);
            });
        });
    }

    @Override protected void onResume(){
        super.onResume();
        if(page!=null)page.onResume();
        if(current!=null){checkedUrl=null;checkBookmark();}
    }

    @Override protected void onPause(){
        if(page!=null){
            page.onPause();
            cookieWriter.execute(()->{
                try{CookieManager.getInstance().flush();}
                catch(RuntimeException ignored){ /* WebView persists cookies on its own as well. */ }
            });
        }
        super.onPause();
    }

    private String origin(){ return URI.create(current).getRawAuthority(); }
    private void updateIdentity(){
        checkBookmark();String host=origin();
        toolbar.identity(pageTitle.isEmpty()?host:pageTitle,host,!pageTitle.isEmpty());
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
                toolbar.progress(value,value<100&&notice==null);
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
                    toolbar.progress(4,true);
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
        toolbar.progress(0,false);
        notice=next;
        content.addView(notice,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showRecovery(){
        showNotice(ReaderRecovery.view(this,chrome,ink,muted,accent,"网页显示已中断","可以重新打开此页，也可以返回刚才的位置。",
                "重新打开网页",()->openPage(null),"关闭网页",this::finish));
    }
    private void showHttpProblem(){showProblem("网页使用 HTTP","可以使用系统浏览器查看此地址。");}
    private void showProblem(String heading,String text){
        pageTitle="";updateIdentity();
        showNotice(ReaderRecovery.view(this,chrome,ink,muted,accent,heading,text,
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
        if(GlassMenu.dismiss(this))return;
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
        bookmarkWriter.shutdown();
        if(page!=null){WebView previous=page;page=null;ReaderViews.dispose(previous);}
        super.onDestroy();
    }
}
