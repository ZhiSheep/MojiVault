package app.moji.vault;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import java.net.URI;
import java.util.Locale;

/** Site identities ship in the APK. Looking up a bookmark never makes a network request. */
final class WebMarks {
    enum Mark {
        GITHUB(R.drawable.web_brand_github,0x58647c,"github.com","github.dev"),
        GITLAB(R.drawable.web_brand_gitlab,0xdb6126,"gitlab.com"),
        GITEE(R.drawable.web_brand_gitee,0xc71e28,"gitee.com"),
        BILIBILI(R.drawable.web_brand_bilibili,0xef78a6,"bilibili.com","b23.tv"),
        YOUTUBE(R.drawable.web_brand_youtube,0xe5363a,"youtube.com","youtu.be"),
        ZHIHU(R.drawable.web_brand_zhihu,0x287de6,"zhihu.com"),
        DOUBAN(R.drawable.web_brand_douban,0x359357,"douban.com"),
        REDNOTE(R.drawable.web_brand_xiaohongshu,0xe3365c,"xiaohongshu.com","xhslink.com"),
        WECHAT(R.drawable.web_brand_wechat,0x32a45c,"weixin.qq.com","wechat.com"),
        NOTION(R.drawable.web_brand_notion,0x6a6973,"notion.so","notion.com","notion.site"),
        FIGMA(R.drawable.web_brand_figma,0xa262cd,"figma.com"),
        ANDROID(R.drawable.web_brand_android,0x379a78,"android.com"),
        BAIDU(R.drawable.web_brand_baidu,0x536ae9,"baidu.com"),
        DRIVE(R.drawable.web_brand_googledrive,0x25866c,"drive.google.com"),
        GOOGLE(R.drawable.web_brand_google,0x427ed9,"google.com","google.cn"),
        OPENAI(R.drawable.web_brand_openai,0x458a7b,"openai.com","chatgpt.com"),
        REDDIT(R.drawable.web_brand_reddit,0xdf612f,"reddit.com","redd.it"),
        WIKIPEDIA(R.drawable.web_brand_wikipedia,0x677384,"wikipedia.org"),
        STACK(R.drawable.web_brand_stackoverflow,0xc87833,"stackoverflow.com"),
        MDN(R.drawable.web_brand_mdnwebdocs,0x478edb,"developer.mozilla.org"),
        APPLE(R.drawable.web_brand_apple,0x697388,"apple.com","icloud.com"),
        X(R.drawable.web_brand_x,0x687485,"x.com","twitter.com"),
        WEBSITE("compass",0x4f94a8), REFERENCE("book-open-text",0x7984bf), TECH("code-xml",0x6389b9),
        JOURNAL("newspaper",0x8a7aa6), VIDEO("clapperboard",0xbf6494), MUSIC("music-2",0xb76d9f),
        PHOTO("images",0x4b938a), MAIL("mail",0x5796b7), MAP("map-pin",0x529171),
        COMMUNITY("message-circle",0x578aa4), SHOP("shopping-bag",0xad8256), LOCAL("server",0x70899b);

        final int graphic, color;
        final String glyph;
        final String[] domains;
        Mark(int graphic,int rgb,String... domains){
            this.graphic=graphic;this.color=0xff000000|rgb;this.domains=domains;this.glyph=null;
        }
        Mark(String glyph,int rgb){
            this.graphic=0;this.color=0xff000000|rgb;this.domains=new String[0];this.glyph=glyph;
        }
    }

    static Mark identify(String url){
        String host=URI.create(url).getHost();
        if(host==null)return Mark.WEBSITE;
        host=host.toLowerCase(Locale.ROOT);
        if(host.endsWith("."))host=host.substring(0,host.length()-1);
        Mark brand=brandForHost(host);
        if(brand!=null)return brand;
        if(host.startsWith("[")||host.indexOf('.')<0||host.endsWith(".local")||host.matches("[0-9.]+"))return Mark.LOCAL;
        if(host.startsWith("www."))host=host.substring(4);
        int dot=host.indexOf('.');
        String name=dot<0?host:host.substring(0,dot);
        switch(name){
            case "docs":case "wiki":case "support":case "learn":case "help":return Mark.REFERENCE;
            case "developer":case "dev":case "git":case "code":case "api":return Mark.TECH;
            case "news":case "blog":case "journal":case "press":return Mark.JOURNAL;
            case "watch":case "video":case "tv":return Mark.VIDEO;
            case "music":case "audio":case "podcasts":return Mark.MUSIC;
            case "photo":case "photos":case "images":case "gallery":return Mark.PHOTO;
            case "mail":case "webmail":case "inbox":return Mark.MAIL;
            case "map":case "maps":return Mark.MAP;
            case "forum":case "community":case "chat":return Mark.COMMUNITY;
            case "shop":case "store":return Mark.SHOP;
            case "nas":case "home":case "router":case "intranet":return Mark.LOCAL;
            default:return Mark.WEBSITE;
        }
    }

    private static Mark brandForHost(String host){
        if(host==null)return null;
        for(Mark mark:Mark.values()){
            for(String domain:mark.domains){
                if(host.equals(domain)||host.endsWith("."+domain))return mark;
            }
        }
        return null;
    }

    /** Recognized account service mark, or null so its owner can show a suitable category. */
    static View knownService(Context c,String service,int glyphDp){
        Mark matched=knownServiceMark(service);
        return matched==null?null:badge(c,matched,glyphDp);
    }

    /** Shared local-only identity lookup for native and Compose renderers. */
    static Mark knownServiceMark(String service){
        if(service==null)return null;
        String name=service.trim().toLowerCase(Locale.ROOT);
        if(name.indexOf('.')>=0){
            String url=WebAddress.input(name);
            if(url==null)return null;
            String host=URI.create(url).getHost();
            if(host!=null&&host.endsWith("."))host=host.substring(0,host.length()-1);
            Mark mark=brandForHost(host);
            return mark;
        }
        Mark matched=null;
        for(Mark mark:Mark.values()){
            if(mark.graphic!=0&&mark.name().equalsIgnoreCase(name)){matched=mark;break;}
        }
        if(matched==null)switch(name){
            case "chatgpt":case "chat gpt":matched=Mark.OPENAI;break;
            case "哔哩哔哩":case "b站":matched=Mark.BILIBILI;break;
            case "知乎":matched=Mark.ZHIHU;break;
            case "豆瓣":matched=Mark.DOUBAN;break;
            case "小红书":case "xiaohongshu":matched=Mark.REDNOTE;break;
            case "微信":case "weixin":matched=Mark.WECHAT;break;
            case "百度":matched=Mark.BAIDU;break;
            case "google drive":case "谷歌云端硬盘":matched=Mark.DRIVE;break;
            case "mdn web docs":case "mdnwebdocs":matched=Mark.MDN;break;
            case "stack overflow":case "stackoverflow":matched=Mark.STACK;break;
            case "twitter":matched=Mark.X;break;
            case "维基百科":matched=Mark.WIKIPEDIA;break;
            case "apple id":case "icloud":matched=Mark.APPLE;break;
            default:return null;
        }
        return matched;
    }

    static View badge(Context c,String url,int glyphDp){return badge(c,identify(url),glyphDp);}

    private static View badge(Context c,Mark mark,int glyphDp){
        boolean dark=Color.luminance(Ui.bg(c))<.35;
        boolean large=glyphDp>=24;
        int light=Color.WHITE;
        int tint=blend(dark?Ui.surface(c):light,mark.color,dark?.27f:.16f);
        int ink=blend(mark.color,dark?light:0xff101725,dark?.61f:.28f);
        if(mark==Mark.GITHUB||mark==Mark.NOTION||mark==Mark.APPLE||mark==Mark.X||mark==Mark.WIKIPEDIA)
            ink=dark?0xfff0f2f5:0xff262b32;
        FrameLayout tile=new FrameLayout(c);
        tile.setBackground(Glass.surface(c,tint,large?16:12));
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        int iconSize=Ui.dp(c,glyphDp);
        View art=mark.graphic==0?new ToolIcon(c,mark.glyph,ink,glyphDp):WebViews.icon(c,mark.graphic,ink);
        tile.addView(art,new FrameLayout.LayoutParams(iconSize,iconSize,Gravity.CENTER));
        return tile;
    }

    private static int blend(int a,int b,float f){
        return Color.rgb(Math.round(Color.red(a)*(1-f)+Color.red(b)*f),Math.round(Color.green(a)*(1-f)+Color.green(b)*f),
                Math.round(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }

    private WebMarks(){}
}
