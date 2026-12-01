package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** View primitives shared by all native tools. Colors follow functional roles. */
public final class Ui {
    static final String[] THEMES={"星蓝","素白","石墨","纸白","松影"};
    // background, card, raised, primary text, secondary text, accent, selected, on selected
    private static final int[][] PALETTES={
        {0xff101113,0xff232426,0xff303236,0xfff5f6f8,0xffb6bbc4,0xff8ab5ff,0xff2468ce,0xffffffff},
        {0xfffafafa,0xfff6f6f5,0xffebebe9,0xff171717,0xff575755,0xff282829,0xff202226,0xffffffff},
        {0xff101216,0xff191c22,0xff242830,0xffeff1fa,0xffb0b9ca,0xffbbcaff,0xff4e609c,0xffffffff},
        {0xfff6f4ef,0xfffffefb,0xffefebe2,0xff30291f,0xff6d6253,0xff874526,0xff884526,0xffffffff},
        {0xff0e1917,0xff192b26,0xff233a31,0xffeaf3eb,0xffb1c5b6,0xff9cdeb4,0xff2c6a49,0xffffffff}
    };
    private Ui() {}
    static int theme(Context c){int i=c.getSharedPreferences("appearance",0).getInt("theme",0);return i>=0&&i<THEMES.length?i:0;}
    static void theme(Context c,int i){if(i>=0&&i<THEMES.length)c.getSharedPreferences("appearance",0).edit().putInt("theme",i).apply();}
    static int sample(int i){return PALETTES[i][5];}
    static final String[] DESCRIPTIONS={"深灰底色 · 钴蓝操作","白色底面 · 黑色控件","炭黑底色 · 雾蓝强调","暖白底色 · 赤陶强调","墨绿底色 · 薄荷强调"};
    static int palette(int theme,int role){return PALETTES[theme][role];}
    static int mix(int a,int b,float amount){return android.graphics.Color.rgb(
            Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*amount),
            Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*amount),
            Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*amount));}
    static int line(Context c){return mix(surface(c),fg(c),.115f);}
    static int tint(Context c){return mix(surface(c),action(c),.23f);}
    static GradientDrawable outline(Context c,int color,int radius,int border){
        GradientDrawable d=shape(c,color,radius);d.setStroke(dp(c,1),border);return d;
    }
    private static int tone(Context c,int index){return PALETTES[theme(c)][index];}
    public static int bg(Context c){return tone(c,0);}
    public static int surface(Context c){return tone(c,1);}
    static int raised(Context c){return tone(c,2);}
    public static int fg(Context c){return tone(c,3);}
    public static int mutedColor(Context c){return tone(c,4);}
    public static int accent(Context c){return tone(c,5);}
    static int action(Context c){return tone(c,6);}
    public static int dp(Context c,int d){return Math.round(d*c.getResources().getDisplayMetrics().density);}
    static void pad(View v,int l,int t,int r,int b){Context c=v.getContext();v.setPadding(dp(c,l),dp(c,t),dp(c,r),dp(c,b));}
    static GradientDrawable shape(Context c,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;
    }
    static void interactive(View view,int color,int radius){
        Context c=view.getContext();
        int ripple=(fg(c)&0xffffff)|0x27000000;
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),shape(c,color,radius),null));
        view.setFocusable(true);
    }
    static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    public static TextView label(Context c,String text,int sp,boolean bold){
        TextView v=new TextView(c);v.setText(text);v.setTextSize(sp);v.setTextColor(fg(c));
        v.setTypeface(Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL),bold?(sp>=24?700:600):400,false));
        v.setIncludeFontPadding(false);
        return v;
    }
    public static TextView muted(Context c,String text){TextView v=label(c,text,14,false);v.setTextColor(mutedColor(c));return v;}
    public static LinearLayout card(Context c){
        LinearLayout v=column(c);v.setBackground(shape(c,surface(c),23));pad(v,17,16,17,16);return v;
    }
    public static void add(LinearLayout parent,View child,int topDp){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(parent.getContext(),topDp);parent.addView(child,p);
    }
    public static EditText field(Context c,String hint){
        EditText e=new EditText(c);e.setTextSize(16);e.setTextColor(fg(c));e.setHintTextColor(mutedColor(c));e.setHint(hint);
        e.setIncludeFontPadding(false);e.setSingleLine(true);e.setMinHeight(dp(c,49));e.setBackground(shape(c,raised(c),12));pad(e,14,8,14,8);return e;
    }
    public static Button button(Context c,String text,boolean primary,Runnable action){
        Button b=new Button(c);b.setAllCaps(false);b.setText(text);b.setTextSize(15);b.setTextColor(primary?tone(c,7):fg(c));
        b.setIncludeFontPadding(false);b.setLetterSpacing(0);b.setTypeface(Typeface.create(Typeface.DEFAULT,550,false));b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setMinWidth(0);b.setMinimumWidth(0);b.setStateListAnimator(null);
        interactive(b,primary?action(c):raised(c),15);pad(b,14,7,14,7);b.setOnClickListener(v->action.run());return b;
    }
    static void window(Activity a,View root){
        Window w=a.getWindow();
        root.setBackgroundColor(bg(a));
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
        });
        a.setContentView(root);
        w.setDecorFitsSystemWindows(false);
        w.setNavigationBarColor(bg(a));w.setStatusBarColor(bg(a));w.setNavigationBarContrastEnforced(false);
        systemBarAppearance(root,bg(a));
        root.requestApplyInsets();
    }
    static void systemBarAppearance(View root,int color){
        int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        int appearance=Color.luminance(color)>.42f?flags:0;
        Runnable apply=()->{
            if(!root.isAttachedToWindow())return;
            WindowInsetsController controller=root.getWindowInsetsController();
            if(controller!=null)controller.setSystemBarsAppearance(appearance,flags);
        };
        if(root.isAttachedToWindow()){apply.run();root.post(apply);}
        else root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){v.removeOnAttachStateChangeListener(this);v.post(apply);}
            @Override public void onViewDetachedFromWindow(View v){}
        });
    }
    static LinearLayout contentScroll(Context c,LinearLayout frame){
        ScrollView scroll=new ScrollView(c);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout center=new FrameLayout(c);scroll.addView(center,new ScrollView.LayoutParams(-1,-2));
        LinearLayout content=column(c);content.setFocusableInTouchMode(true);pad(content,18,14,18,30);
        int max=dp(c,820);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        center.addView(content,params);
        center.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l==or-ol)return;
            int width=Math.min(max,r-l);
            if(width>0&&content.getLayoutParams().width!=width){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)content.getLayoutParams();p.width=width;content.setLayoutParams(p);}
        });
        return content;
    }
    public static LinearLayout screen(Activity a,String title,Runnable back){
        LinearLayout frame=column(a);
        LinearLayout bar=row(a);pad(bar,12,4,16,4);bar.setMinimumHeight(dp(a,56));
        if(back!=null){
            ToolIcon icon=new ToolIcon(a,"back",fg(a));icon.setContentDescription("返回");icon.setBackground(Glass.control(a,surface(a),24));icon.setFocusable(true);icon.setOnClickListener(v->back.run());
            bar.addView(icon,new LinearLayout.LayoutParams(dp(a,44),dp(a,44)));
        }
        TextView heading=label(a,title,19,true);pad(heading,12,0,0,0);heading.setAccessibilityHeading(true);
        bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));frame.addView(bar);
        LinearLayout content=contentScroll(a,frame);window(a,frame);return content;
    }
}
