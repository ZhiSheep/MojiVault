package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    static final String[] THEMES={"深色","浅色"};
    static final String[] STYLES={"系统玻璃","黑白极简","苹果灵感","炭黑工作台","曜黑章节","象牙潮汐","珊瑚韵律"};
    // background, card, raised, primary text, secondary text, accent, selected, on selected
    private static final int[][] PALETTES={
        {0xff101010,0xff202020,0xff303030,0xfff5f5f5,0xffb6b6b6,0xffededed,0xfff0f0f0,0xff161616},
        {0xfff7f7f7,0xffffffff,0xffeaeaea,0xff171717,0xff626262,0xff282828,0xff202020,0xffffffff}
    };
    private static final int[][] MINIMAL_PALETTES={
        {0xff090909,0xff1b1b1b,0xff292929,0xfff1f1f1,0xffb3b3b3,0xffeaeaea,0xffe6e6e6,0xff121212},
        {0xfffafafa,0xffffffff,0xfff1f1f1,0xff222222,0xff6c6c6c,0xff222222,0xff252525,0xffffffff}
    };
    // Grouped surfaces and system-blue actions with high-contrast labels.
    private static final int[][] APPLE_PALETTES={
        {0xff000000,0xff1c1c1e,0xff2c2c2e,0xfff5f5f7,0xffb5b5bb,0xff0a84ff,0xff0a84ff,0xff001b36},
        {0xfff2f2f7,0xffffffff,0xffe8e8ed,0xff1c1c1e,0xff626269,0xff007aff,0xff007aff,0xff0c1218}
    };
    // Opaque workspace surfaces avoid backdrop sampling in protected windows.
    private static final int[][] WORKBENCH_PALETTES={
        {0xff19191b,0xff222224,0xff28282c,0xffceced0,0xffa1a1a5,0xff52c889,0xffdbdbd9,0xff19191b},
        {0xfff3f5f3,0xffffffff,0xffe8ece9,0xff202522,0xff606c65,0xff237449,0xff202522,0xffffffff}
    };
    private static int runtimeStyle=-1;
    private Ui() {}
    static int theme(Context c){int i=c.getSharedPreferences("appearance",0).getInt("theme",0);return i==1||i==3?1:0;}
    static void theme(Context c,int i){if(i>=0&&i<THEMES.length)c.getSharedPreferences("appearance",0).edit().putInt("theme",i).apply();}
    static int style(Context c){int value=runtimeStyle>=0?runtimeStyle:c.getSharedPreferences("appearance",0).getInt("style",DesignTokens.ONYX);return value>=0&&value<STYLES.length?value:DesignTokens.ONYX;}
    static void style(Context c,int value){if(value>=0&&value<STYLES.length)c.getSharedPreferences("appearance",0).edit().putInt("style",value).apply();}
    /** Reader runs in a separate process; receive the current style with the launching intent. */
    static void runtimeStyle(int value){runtimeStyle=value>=0&&value<STYLES.length?value:-1;}
    static int sample(int i){return PALETTES[i][5];}
    static final String[] DESCRIPTIONS={"黑色底面 · 浅色文字","白色底面 · 深色文字"};
    static int palette(int theme,int role){return PALETTES[theme][role];}
    static int palette(int style,int theme,int role){
        if(style>=DesignTokens.ONYX&&style<=DesignTokens.CORAL)return DesignTokens.palette(style,theme,role);
        return (style==1?MINIMAL_PALETTES:style==2?APPLE_PALETTES:style==3?WORKBENCH_PALETTES:PALETTES)[theme][role];
    }
    static boolean apple(Context c){return style(c)==2;}
    static boolean referenceIcons(Context c){return apple(c)||style(c)>=DesignTokens.ONYX;}
    static boolean flat(Context c){return style(c)==1||style(c)==3||style(c)>=DesignTokens.ONYX;}
    static int mix(int a,int b,float amount){return android.graphics.Color.rgb(
            Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*amount),
            Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*amount),
            Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*amount));}
    static int lineFor(int style,int theme){
        if(style==DesignTokens.ONYX)return DesignTokens.lift(theme);
        if(style==DesignTokens.IVORY)return theme==0?0xff2c2a27:0xffe9e5dc;
        if(style==DesignTokens.CORAL)return theme==0?0xff33312e:0xffe8e4de;
        return style==3?(theme==0?0xff303033:0xffd9dfda):mix(palette(style,theme,1),palette(style,theme,3),.115f);
    }
    static int titleFor(int style,int theme){return style==3&&theme==0?0xffd9d9db:palette(style,theme,3);}
    static int numberFor(int style,int theme){return style==3&&theme==0?0xffdedee0:palette(style,theme,3);}
    static int line(Context c){return lineFor(style(c),theme(c));}
    static int tint(Context c){return mix(surface(c),action(c),.23f);}
    static GradientDrawable outline(Context c,int color,int radius,int border){
        GradientDrawable d=shape(c,color,radius);d.setStroke(dp(c,1),border);return d;
    }
    private static int tone(Context c,int index){return palette(style(c),theme(c),index);}
    public static int bg(Context c){return tone(c,0);}
    public static int surface(Context c){return tone(c,1);}
    static int raised(Context c){return tone(c,2);}
    public static int fg(Context c){return tone(c,3);}
    public static int mutedColor(Context c){return tone(c,4);}
    public static int accent(Context c){return tone(c,5);}
    static int action(Context c){return tone(c,6);}
    static int onAction(Context c){return tone(c,7);}
    public static int dp(Context c,int d){return Math.round(d*c.getResources().getDisplayMetrics().density);}
    static void pad(View v,int l,int t,int r,int b){Context c=v.getContext();v.setPadding(dp(c,l),dp(c,t),dp(c,r),dp(c,b));}
    // Keep the same softly rounded scale in View and Compose components.
    static int cornerRadius(int style,int radius){
        if(style==DesignTokens.CORAL&&radius>0&&radius<40){
            if(radius<=5)return 4;
            if(radius<=10)return 10;
            if(radius<=16)return 16;
            if(radius<=23)return 20;
            return 24;
        }
        if(style==DesignTokens.ONYX&&radius>0&&radius<40){
            if(radius<=5)return 5;
            if(radius<=10)return 10;
            if(radius<=14)return DesignTokens.KEY_RADIUS_DP;
            if(radius<=20)return DesignTokens.ROW_RADIUS_DP;
            if(radius<=23)return DesignTokens.TILE_RADIUS_DP;
            if(radius<=26)return DesignTokens.STAGE_RADIUS_DP;
            return DesignTokens.CARD_RADIUS_DP;
        }
        return style==3?Math.min(radius,12):style==1&&radius>0?Math.max(4,Math.round(radius*.64f)):radius;
    }
    static GradientDrawable shape(Context c,int color,int radius){
        int corner=cornerRadius(style(c),radius);
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,corner));return d;
    }
    static void interactive(View view,int color,int radius){
        Context c=view.getContext();
        if(style(c)==2||style(c)>=DesignTokens.ONYX){view.setBackground(shape(c,color,radius));view.setFocusable(true);Motion.pressFeedback(view);return;}
        int ripple=(fg(c)&0xffffff)|0x27000000;
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),shape(c,color,radius),null));
        view.setFocusable(true);
    }
    static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    public static TextView label(Context c,String text,int sp,boolean bold){
        TextView v=new TextView(c);v.setText(text);v.setTextSize(sp);v.setTextColor(fg(c));
        int weight=style(c)==DesignTokens.ONYX?(bold?(sp>=24?800:700):500):(bold?(sp>=24?700:600):400);
        String family=style(c)==DesignTokens.IVORY&&bold&&sp>=18?"serif":"sans-serif";
        v.setTypeface(Typeface.create(Typeface.create(family,Typeface.NORMAL),weight,false));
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
        interactive(b,primary?action(c):raised(c),style(c)>=DesignTokens.ONYX?9999:15);pad(b,14,7,14,7);b.setOnClickListener(v->action.run());return b;
    }
    static void window(Activity a,View root){window(a,root,false);}

    static void finishPageTransition(Activity a){
        ViewGroup host=a.findViewById(android.R.id.content);if(host!=null)PageTransition.finishPending(host);
    }
    static void window(Activity a,View root,boolean animatePageChange){
        Window w=a.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(bg(a)));
        if(style(a)==DesignTokens.IVORY){
            int page=bg(a),tide=mix(page,DesignTokens.IVORY_SAND,theme(a)==0?.12f:.38f);
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{page,page,tide}));
        }else root.setBackgroundColor(bg(a));
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
        });
        ViewGroup host=a.findViewById(android.R.id.content);
        if(host!=null)PageTransition.finishPending(host);
        if(animatePageChange&&Motion.enabled()&&host!=null&&host.isAttachedToWindow()&&host.getChildCount()==1){
            PageTransition.start(host,root);
        }else a.setContentView(root);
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
    /** Short confirmations stay inside the current page and leave with it. */
    static void confirm(Activity activity,String message){
        FrameLayout root=screenRoot(activity);
        if(root==null||activity.isFinishing()||activity.isDestroyed())return;
        String tag="moji-confirmation";
        View old=root.findViewWithTag(tag);
        if(old!=null){old.animate().cancel();root.removeView(old);}
        TextView label=label(activity,message,14,true);
        label.setTag(tag);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        label.setTextColor(onAction(activity));
        label.setBackground(shape(activity,action(activity),22));
        pad(label,20,11,20,11);
        label.setElevation(dp(activity,6));
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER_HORIZONTAL|android.view.Gravity.BOTTOM);
        params.bottomMargin=dp(activity,92);
        root.addView(label,params);
        Motion.enter(label);
        android.view.accessibility.AccessibilityManager accessibility=activity.getSystemService(android.view.accessibility.AccessibilityManager.class);
        int duration=accessibility.getRecommendedTimeoutMillis(2000,android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        label.postDelayed(()->{
            if(label.getParent()!=root||!label.isAttachedToWindow())return;
            if(!Motion.enabled())root.removeView(label);
            else label.animate().alpha(0f).setDuration(140).withEndAction(()->root.removeView(label)).start();
        },duration);
    }

    static FrameLayout screenRoot(Activity a){
        View child=pageRoot(a);
        return child instanceof FrameLayout?(FrameLayout)child:null;
    }
    static View pageRoot(Activity a){
        ViewGroup content=a.findViewById(android.R.id.content);if(content==null)return null;
        return PageTransition.currentPage(content);
    }
    static View scrollLayer(View content){View node=content;while(node!=null&&!(node instanceof ScrollView))node=node.getParent() instanceof View?(View)node.getParent():null;return node;}
    public static LinearLayout screen(Activity a,String title,Runnable back){
        return screen(a,title,back,null);
    }
    static LinearLayout screen(Activity a,String title,Runnable back,java.util.function.Consumer<LinearLayout> actions){
        FrameLayout root=new FrameLayout(a);LinearLayout frame=column(a);root.addView(frame,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=row(a);pad(bar,18,4,18,4);bar.setMinimumHeight(dp(a,56));
        if(style(a)==3){View mark=new View(a);mark.setBackground(shape(a,titleFor(style(a),theme(a)),2));LinearLayout.LayoutParams m=new LinearLayout.LayoutParams(dp(a,3),dp(a,18));m.rightMargin=dp(a,10);bar.addView(mark,m);}
        TextView heading=label(a,title,21,true);heading.setAccessibilityHeading(true);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        if(style(a)==3&&theme(a)==0){heading.setTextColor(titleFor(3,0));heading.setTypeface(Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL),600,false));}
        if(actions!=null)actions.accept(bar);frame.addView(bar);
        LinearLayout content=contentScroll(a,frame);window(a,root);return content;
    }
}
