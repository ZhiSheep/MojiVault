package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Native building blocks for credential rows, segmented choices, and the image import hero. */
final class VaultUi {
    private VaultUi() {}

    static android.app.AlertDialog.Builder dialog(Context c){
        boolean light=android.graphics.Color.luminance(Ui.bg(c))>.5f;
        return new android.app.AlertDialog.Builder(c,light?android.R.style.Theme_Material_Light_Dialog_Alert:android.R.style.Theme_Material_Dialog_Alert);
    }
    static android.app.AlertDialog show(android.app.AlertDialog.Builder builder){
        android.app.AlertDialog dialog=builder.create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        for(int which:new int[]{android.app.AlertDialog.BUTTON_POSITIVE,android.app.AlertDialog.BUTTON_NEGATIVE,android.app.AlertDialog.BUTTON_NEUTRAL}){
            android.widget.Button button=dialog.getButton(which);if(button!=null)button.setTextColor(Ui.accent(dialog.getContext()));
        }
        return dialog;
    }
    static void space(LinearLayout row,int width){
        row.addView(new View(row.getContext()),new LinearLayout.LayoutParams(Ui.dp(row.getContext(),width),1));
    }
    static void flex(LinearLayout row,View view){
        row.addView(view,new LinearLayout.LayoutParams(0,-2,1));
    }
    static LinearLayout shell(Context c) {
        LinearLayout group=Ui.column(c);group.setBackground(Glass.surface(c,Ui.surface(c),20));
        group.setClipToOutline(true);return group;
    }
    static LinearLayout section(LinearLayout parent,String title,String count,int top){
        Context c=parent.getContext();LinearLayout row=Ui.row(c);
        TextView h=Ui.label(c,title,18,true);h.setAccessibilityHeading(true);flex(row,h);
        if(!count.isEmpty())row.addView(Ui.muted(c,count));
        Ui.add(parent,row,top);return row;
    }
    static void line(LinearLayout parent,int left){
        Context c=parent.getContext();View line=new View(c);line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.setBackgroundColor(Ui.mix(Ui.surface(c),Ui.mutedColor(c),.18f));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Ui.dp(c,1));lp.leftMargin=Ui.dp(c,left);lp.rightMargin=Ui.dp(c,14);parent.addView(line,lp);
    }
    static TextView chip(Context c,String value){
        TextView t=Ui.label(c,value,12,true);t.setTextColor(Ui.accent(c));Ui.pad(t,9,4,9,4);
        t.setBackground(Ui.shape(c,Ui.mix(Ui.surface(c),Ui.accent(c),.14f),16));return t;
    }
    static View icon(Context c,String name,int size,boolean tinted) {
        ToolIcon icon=new ToolIcon(c,name,tinted?Ui.accent(c):Ui.mutedColor(c),size);
        if(tinted)icon.setBackground(Ui.shape(c,Ui.mix(Ui.surface(c),Ui.accent(c),.14f),12));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;
    }
    static void square(LinearLayout row,View v,int dp){
        int s=Ui.dp(row.getContext(),dp);row.addView(v,new LinearLayout.LayoutParams(s,s));
    }
    private static final class ServiceKind {
        final String icon;
        final Pattern names;
        ServiceKind(String icon,String tokens,String aliases){
            this.icon=icon;
            names=Pattern.compile("(?<![a-z0-9])(?:"+tokens+")(?![a-z0-9])|"+aliases);
        }
    }
    // Match only the displayed service label, on this device. A username can be an email
    // address for any service, so it is deliberately excluded from category selection.
    private static final ServiceKind[] SERVICE_KINDS={
        new ServiceKind("mail","mail|email|e-mail|gmail|outlook|hotmail|yahoo mail|protonmail|fastmail","邮箱|郵箱|郵件|邮件|信箱"),
        new ServiceKind("credit-card","bank|credit card|paypal|alipay|stripe|wise","银行|銀行|信用卡|支付宝|支付寶|钱包|錢包"),
        new ServiceKind("gamepad-2","steam|playstation|xbox|nintendo|battle\\.net|epic games|gaming","游戏|遊戲|任天堂"),
        new ServiceKind("code-xml","github|gitlab|gitee|bitbucket|docker|npm|codeberg","代码|代碼|仓库|倉庫"),
        new ServiceKind("pen-tool","figma|sketch|canva|adobe","设计|設計"),
        new ServiceKind("message-circle","wechat|telegram|signal|discord|slack|whatsapp|qq","微信|钉钉|釘釘|聊天"),
        new ServiceKind("cloud","cloud|icloud|onedrive|dropbox|drive|nextcloud|webdav","网盘|網盤|云盘|雲盤|云端|雲端"),
        new ServiceKind("server","server|router|nas|synology|vps|aws|azure|ssh","服务器|伺服器|路由器|群晖|群暉"),
        new ServiceKind("briefcase","notion|linear|office|workspace|jira|asana","办公|辦公|工作台|工作区|工作區"),
        new ServiceKind("user-round","apple id|apple account|google|microsoft","个人账户|個人帳戶|微软|微軟")
    };
    private static final Pattern WEB_LABEL=Pattern.compile("(?:(?:https?://)?(?:[\\p{L}0-9-]+\\.)+[\\p{L}]{2,63})(?::[0-9]+)?(?:[/?#]\\S*)?");
    static String serviceGlyph(String name){
        String text=Normalizer.normalize(name,Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
        boolean website=WEB_LABEL.matcher(text).matches();
        if(website){
            int start=text.startsWith("https://")?8:text.startsWith("http://")?7:0;
            int end=start;
            while(end<text.length()&&"/?#:".indexOf(text.charAt(end))<0)end++;
            text=text.substring(start,end);
        }
        for(ServiceKind kind:SERVICE_KINDS)if(kind.names.matcher(text).find())return kind.icon;
        return website?"globe":"key-round";
    }
    static View serviceIcon(Context c,String name,int size) {
        int glyphSize=size>=46?26:21;
        View brand=WebMarks.knownService(c,name,glyphSize);
        if(brand!=null)return brand;
        int foreground=Ui.accent(c);
        View symbol=new ToolIcon(c,serviceGlyph(name),foreground,glyphSize);
        symbol.setBackground(Ui.outline(c,Ui.mix(Ui.surface(c),foreground,.10f),size>=46?16:12,Ui.mix(Ui.surface(c),foreground,.23f)));
        symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return symbol;
    }
    static void chevron(LinearLayout row,boolean down){
        View arrow=icon(row.getContext(),down?"chevron-down":"forward",16,false);
        square(row,arrow,18);
    }
    static View favorite(Context c,boolean saved,String name,boolean standalone){
        View star=new ToolIcon(c,"star",saved?Ui.accent(c):Ui.mutedColor(c),standalone?23:19);
        int fill=saved?Ui.tint(c):standalone?Ui.surface(c):0;
        Ui.interactive(star,fill,24);star.setSelected(saved);star.setStateDescription(saved?"已星标":"未星标");
        star.setContentDescription((saved?"取消星标":"添加星标")+(name.isEmpty()?"":" "+name));
        return star;
    }
    static LinearLayout identity(Context c,String service,String user,int size){
        LinearLayout row=Ui.row(c);square(row,serviceIcon(c,service,size),size);space(row,12);
        LinearLayout copy=Ui.column(c);
        TextView title=Ui.label(c,service,size>=48?25:16,true);limited(title,2);Ui.add(copy,title,0);
        TextView subtitle=Ui.muted(c,user.isEmpty()?"未填写账号":user);limited(subtitle,2);Ui.add(copy,subtitle,2);
        flex(row,copy);return row;
    }
    static void limited(TextView text,int lines){text.setMaxLines(lines);text.setEllipsize(TextUtils.TruncateAt.END);}
    static View actionIcon(Context c,String glyph,String name,Runnable click){
        ToolIcon b=new ToolIcon(c,glyph,Ui.accent(c),20);Ui.interactive(b,0x00000000,24);
        b.setContentDescription(name);b.setOnClickListener(v->click.run());return b;
    }
    static TextView textAction(Context c,String name,Runnable click){
        TextView v=Ui.label(c,name,14,true);v.setTextColor(Ui.accent(c));v.setGravity(Gravity.CENTER);
        Ui.pad(v,10,4,10,4);v.setMinHeight(Ui.dp(c,46));Ui.interactive(v,0x00000000,16);v.setOnClickListener(w->click.run());return v;
    }
    static LinearLayout segments(LinearLayout parent,String[] titles,int selected,java.util.function.IntConsumer choose){
        Context c=parent.getContext();LinearLayout row=Ui.row(c);Ui.pad(row,3,3,3,3);row.setBackground(Glass.surface(c,Ui.surface(c),17));
        for(int i=0;i<titles.length;i++){
            final int index=i;boolean on=i==selected;
            TextView tab=Ui.label(c,titles[i],14,on);tab.setSelected(on);tab.setGravity(Gravity.CENTER);
            tab.setTextColor(on?Ui.accent(c):Ui.mutedColor(c));
            if(on){tab.setBackground(Glass.control(c,Ui.tint(c),14));tab.setFocusable(true);}
            else Ui.interactive(tab,0,14);
            Ui.pad(tab,4,8,4,8);tab.setMinHeight(Ui.dp(c,43));tab.setOnClickListener(v->choose.accept(index));
            flex(row,tab);
        }
        Ui.add(parent,row,12);return row;
    }
    static void nav(LinearLayout parent,int selected,Runnable... destinations) {
        Context c=parent.getContext();String[] names={"账号","历史密码","备份","偏好"};
        String[] glyphs={"vault","history","backup","settings"};
        HorizontalScrollView strip=new HorizontalScrollView(c);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout items=Ui.row(c);
        for(int i=0;i<names.length;i++){
            boolean active=i==selected;LinearLayout item=Ui.row(c);item.setGravity(Gravity.CENTER);Ui.pad(item,11,4,11,4);
            item.setMinimumHeight(Ui.dp(c,46));
            if(active){item.setBackground(Glass.control(c,Ui.tint(c),24));item.setFocusable(true);}
            else Ui.interactive(item,0,24);
            square(item,new ToolIcon(c,glyphs[i],active?Ui.accent(c):Ui.mutedColor(c),16),18);space(item,4);
            TextView text=Ui.label(c,names[i],13,active);text.setTextColor(active?Ui.accent(c):Ui.mutedColor(c));item.addView(text);
            item.setSelected(active);int index=i;item.setOnClickListener(v->destinations[index].run());items.addView(item);
        }
        strip.addView(items);Ui.add(parent,strip,0);
    }
    static void hero(LinearLayout parent,String title,String description,String button,Runnable action){
        Context c=parent.getContext();LinearLayout hero=Ui.row(c);hero.setGravity(Gravity.CENTER_VERTICAL);Ui.pad(hero,18,17,12,17);
        hero.setBackground(Glass.surface(c,Ui.tint(c),22));
        LinearLayout words=Ui.column(c);TextView heading=Ui.label(c,title,21,true);heading.setAccessibilityHeading(true);
        Ui.add(words,heading,0);Ui.add(words,Ui.muted(c,description),6);
        if(button!=null){
            android.widget.Button primary=Ui.button(c,button,true,action);primary.setTextSize(14);Ui.pad(primary,15,6,15,6);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.topMargin=Ui.dp(c,12);words.addView(primary,lp);
        }
        flex(hero,words);space(hero,10);ScannerArt art=new ScannerArt(c);
        int side=c.getResources().getConfiguration().screenWidthDp<350?54:76;square(hero,art,side);Ui.add(parent,hero,12);
    }
    private static final class ScannerArt extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        ScannerArt(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        protected void onDraw(Canvas canvas){
            super.onDraw(canvas);Context c=getContext();float d=Math.min(getWidth(),getHeight())/80f;
            canvas.save();canvas.translate((getWidth()-80*d)/2,(getHeight()-80*d)/2);canvas.scale(d,d);
            p.setStyle(Paint.Style.FILL);p.setColor(Ui.mix(Ui.surface(c),Ui.accent(c),.22f));canvas.save();canvas.rotate(9,42,42);canvas.drawRoundRect(16,12,66,69,8,8,p);canvas.restore();
            p.setColor(Ui.raised(c));canvas.drawRoundRect(10,13,63,65,8,8,p);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(2);p.setColor(Ui.mutedColor(c));canvas.drawLine(21,29,48,29,p);
            p.setColor(Ui.accent(c));canvas.drawLine(21,36,36,36,p);canvas.drawLine(21,46,49,46,p);
            p.setStrokeWidth(3.2f);canvas.drawLine(5,22,5,12,p);canvas.drawLine(5,12,16,12,p);
            canvas.drawLine(60,64,70,64,p);canvas.drawLine(70,64,70,54,p);
            p.setColor(Ui.accent(c));canvas.drawLine(5,40,69,40,p);canvas.restore();
        }
    }
}
