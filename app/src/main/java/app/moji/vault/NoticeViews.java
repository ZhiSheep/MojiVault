package app.moji.vault;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

/** Native presentation shared by the notification workspace and its rules editor. */
final class NoticeViews {
    private final Context c;
    private static final ExecutorService ICONS=Executors.newSingleThreadExecutor();
    private static final LruCache<String,Drawable.ConstantState> CACHE=new LruCache<>(96);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    NoticeViews(Context c){this.c=c;}
    int d(int n){return Ui.dp(c,n);}
    LinearLayout col(){return Ui.column(c);}
    LinearLayout row(){return Ui.row(c);}
    TextView small(String text){TextView t=Ui.muted(c,text);t.setTextSize(12);return t;}
    void weight(LinearLayout row,View child){row.addView(child,new LinearLayout.LayoutParams(0,-2,1));}
    void gap(LinearLayout row,int n){row.addView(new View(c),new LinearLayout.LayoutParams(d(n),1));}
    void oneLine(TextView text){text.setMaxLines(1);text.setEllipsize(TextUtils.TruncateAt.END);}
    void padded(View v,int x,int y){Ui.pad(v,x,y,x,y);}
    void click(View v,int fill,int radius,Runnable run){
        Ui.interactive(v,fill,radius);v.setOnClickListener(w->run.run());v.setFocusable(true);
    }
    Button pill(String text,boolean selected,Runnable run){
        Button b=Ui.button(c,text,selected,run);b.setTextSize(13);b.setMinHeight(0);b.setMinimumHeight(d(40));
        b.setSingleLine();b.setEllipsize(TextUtils.TruncateAt.END);Ui.interactive(b,selected?Ui.action(c):Ui.raised(c),28);
        padded(b,12,3);return b;
    }
    TextView link(String text,Runnable run){
        TextView t=Ui.label(c,text,13,true);t.setTextColor(Ui.accent(c));t.setMinHeight(d(44));t.setGravity(Gravity.CENTER);
        click(t,Color.TRANSPARENT,22,run);padded(t,8,0);return t;
    }
    LinearLayout segmented(String[] labels,int selected,IntConsumer select){
        boolean apple=Ui.apple(c);
        LinearLayout rail=row();rail.setBackground(Ui.shape(c,Ui.raised(c),apple?12:26));padded(rail,3,3);
        for(int i=0;i<labels.length;i++){
            int idx=i;boolean on=i==selected;Button b=pill(labels[i],on,()->select.accept(idx));
            if(apple){
                int selectedSurface=Ui.theme(c)==1?Ui.surface(c):Ui.mix(Ui.raised(c),Ui.fg(c),.14f);
                b.setTextColor(on?Ui.fg(c):Ui.mutedColor(c));
                Ui.interactive(b,on?selectedSurface:Color.TRANSPARENT,9);
            }else if(!on)Ui.interactive(b,Color.TRANSPARENT,23);
            b.setSelected(on);b.setMinHeight(0);b.setMinimumHeight(0);padded(b,3,2);
            rail.addView(b,new LinearLayout.LayoutParams(0,d(apple?48:38),1));
        }
        return rail;
    }
    void line(LinearLayout l){View v=new View(c);v.setBackgroundColor((Ui.mutedColor(c)&0xffffff)|0x30000000);l.addView(v,new LinearLayout.LayoutParams(-1,d(1)));}
    void section(LinearLayout parent,String title,String caption,Runnable action){
        LinearLayout header=row();TextView heading=Ui.label(c,title,19,true);heading.setAccessibilityHeading(true);weight(header,heading);
        if(caption!=null)header.addView(action==null?small(caption):link(caption,action));
        header.setMinimumHeight(d(39));Ui.add(parent,header,14);
    }
    View badge(String glyph,int size){
        ToolIcon icon=new ToolIcon(c,glyph,Ui.accent(c),size<37?18:23);
        if(Ui.style(c)!=1)icon.setBackground(Ui.shape(c,Ui.raised(c),size/3));return icon;
    }
    View appIcon(String pkg,int size){
        FrameLayout wrap=new FrameLayout(c);
        wrap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        wrap.setBackground(Ui.shape(c,Ui.raised(c),size/3));wrap.setClipToOutline(true);
        ToolIcon fallback=new ToolIcon(c,"bell",Ui.mutedColor(c),Math.min(25,Math.max(15,size/2)));
        wrap.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        ImageView img=new ImageView(c);img.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        wrap.addView(img,new FrameLayout.LayoutParams(-1,-1));
        Drawable.ConstantState cached=CACHE.get(pkg);
        if(cached!=null){img.setImageDrawable(cached.newDrawable(c.getResources()));fallback.setVisibility(View.INVISIBLE);}
        else{
            Context app=c.getApplicationContext();
            ICONS.execute(()->{try{Drawable icon=app.getPackageManager().getApplicationIcon(pkg);
                if(icon==null)return;
                Drawable.ConstantState state=icon.getConstantState();if(state!=null)CACHE.put(pkg,state);
                MAIN.post(()->{img.setImageDrawable(icon);fallback.setVisibility(View.INVISIBLE);});
            }catch(android.content.pm.PackageManager.NameNotFoundException|android.content.res.Resources.NotFoundException|SecurityException ignored){}});
        }
        return wrap;
    }
    LinearLayout entry(View icon,String title,String description,String end,Runnable action){
        LinearLayout line=row();int size=40;
        line.addView(icon,new LinearLayout.LayoutParams(d(size),d(size)));gap(line,12);
        LinearLayout text=col();TextView head=Ui.label(c,title,16,true);oneLine(head);text.addView(head);
        if(description!=null&&!description.isEmpty()){TextView sub=small(description);sub.setMaxLines(2);sub.setEllipsize(TextUtils.TruncateAt.END);Ui.add(text,sub,3);}
        weight(line,text);
        if(end!=null){gap(line,6);TextView value=small(end);value.setTextColor(Ui.accent(c));line.addView(value);}
        if(action!=null){gap(line,4);line.addView(new ToolIcon(c,"forward",Ui.mutedColor(c),15),new LinearLayout.LayoutParams(d(16),d(26)));click(line,Color.TRANSPARENT,13,action);}
        padded(line,2,9);line.setMinimumHeight(d(62));return line;
    }
    void info(LinearLayout parent,String title,String copy){
        TextView t=Ui.label(c,title,16,true);Ui.add(parent,t,10);
        TextView body=Ui.muted(c,copy);body.setLineSpacing(d(2),1);Ui.add(parent,body,5);
    }
}
