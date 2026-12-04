package app.moji.vault

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

/** An isolated official-domain sign-in page; no JavaScript bridge or password capture. */
internal class NeteaseLoginActivity:MojiActivity() {
    private var web:WebView?=null
    private val handler=Handler(Looper.getMainLooper())
    private var ready=false
    private var delivered=false
    private var foreground=false
    private val check=object:Runnable {
        override fun run() {
            if(!ready||!foreground||delivered||isFinishing||isDestroyed)return
            val raw=CookieManager.getInstance().getCookie("https://music.163.com/").orEmpty()
            val cookie=NeteaseCookies.filter(raw)
            if(cookie.isNotEmpty()) {
                delivered=true;handler.removeCallbacks(this)
                setResult(Activity.RESULT_OK,Intent().putExtra(EXTRA_COOKIE,cookie))
                CookieManager.getInstance().removeAllCookies(null)
                finish()
            } else handler.postDelayed(this,1500)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);SecurityWindow.apply(this,window);MojiApplication.prepareMusicLogin()
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setBackgroundColor(Ui.bg(this@NeteaseLoginActivity)) }
        val heading=TextView(this).apply {
            text="登录网易云音乐";textSize=20f;setTextColor(Ui.fg(this@NeteaseLoginActivity));setTypeface(typeface,android.graphics.Typeface.BOLD)
            gravity=Gravity.CENTER_VERTICAL;setPadding(Ui.dp(this@NeteaseLoginActivity,20),0,0,0)
        }
        root.addView(heading,LinearLayout.LayoutParams(-1,Ui.dp(this,60)))
        val page=WebView(this);web=page
        page.settings.apply {
            javaScriptEnabled=true;domStorageEnabled=true;allowFileAccess=false;allowContentAccess=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically=false;setSupportMultipleWindows(false)
        }
        page.webChromeClient=WebChromeClient()
        page.webViewClient=object:WebViewClient() {
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean = !allowed(request.url)
            override fun onReceivedSslError(view:WebView,handler:SslErrorHandler,error:SslError){handler.cancel()}
            override fun onPageFinished(view:WebView,url:String){super.onPageFinished(view,url);if(ready&&foreground&&!delivered){handler.removeCallbacks(check);handler.post(check)}}
            override fun doUpdateVisitedHistory(view:WebView,url:String,isReload:Boolean){super.doUpdateVisitedHistory(view,url,isReload);if(ready&&foreground&&!delivered){handler.removeCallbacks(check);handler.post(check)}}
        }
        root.addView(page,LinearLayout.LayoutParams(-1,0,1f));Ui.window(this,root)
        val cookies=CookieManager.getInstance();cookies.setAcceptCookie(true);cookies.setAcceptThirdPartyCookies(page,true)
        cookies.removeAllCookies {
            if(!isFinishing&&!isDestroyed){ready=true;page.loadUrl("https://music.163.com/m/login");if(foreground)handler.post(check)}
        }
    }
    override fun onStart(){SecurityWindow.apply(this,window);super.onStart()}
    override fun onPause(){foreground=false;handler.removeCallbacks(check);web?.onPause();super.onPause()}
    override fun onResume(){super.onResume();foreground=true;web?.onResume();if(ready&&!delivered){handler.removeCallbacks(check);handler.post(check)}}
    override fun onDestroy(){
        handler.removeCallbacks(check);web?.stopLoading();web?.destroy();web=null
        CookieManager.getInstance().removeAllCookies(null);super.onDestroy()
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed(){val page=web;if(page!=null&&page.canGoBack())page.goBack() else super.onBackPressed()}
    private fun allowed(uri:Uri):Boolean {
        val host=uri.host.orEmpty().lowercase();return uri.scheme=="https" &&
            (host=="163.com"||host.endsWith(".163.com")||host=="126.net"||host.endsWith(".126.net")||host=="netease.com"||host.endsWith(".netease.com"))
    }
    companion object { const val EXTRA_COOKIE="netease.session" }
}

internal object NeteaseCookies {
    fun filter(raw:String):String {
        if(raw.length>16_384||raw.any { it=='\r'||it=='\n'||it=='\u0000' })return ""
        val values=LinkedHashMap<String,String>()
        raw.split(';').forEach { item ->
            val split=item.trim().indexOf('=');if(split<=0)return@forEach
            val key=item.trim().substring(0,split);val value=item.trim().substring(split+1)
            if(key in setOf("MUSIC_U","__csrf","NMTID","WNMCID")&&value.isNotBlank())values[key]=value
        }
        if(values["MUSIC_U"].isNullOrBlank())return ""
        val cookie=values.entries.joinToString("; "){"${it.key}=${it.value}"}
        return if(cookie.length<=8000)cookie else ""
    }
}
