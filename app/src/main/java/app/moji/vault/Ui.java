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
    private Ui() {}
    static final int SYSTEM=-1, DARK=0, LIGHT=1;
    static String colorLabel(int mode){
        return mode==DARK?"深色":mode==LIGHT?"浅色":"跟随系统";
    }
    static int colorMode(Context c){
        // The WebView process may have a stale SharedPreferences cache.
        if(c instanceof ReaderActivity && ((ReaderActivity)c).getIntent().hasExtra(ReaderActivity.EXTRA_MODE))
            return ((ReaderActivity)c).getIntent().getIntExtra(ReaderActivity.EXTRA_MODE,SYSTEM);
        int saved=c.getSharedPreferences("appearance",0).getInt("theme",SYSTEM);
        // Legacy values 2 and 3 also encoded dark and light respectively.
        return saved==0||saved==2?DARK:saved==1||saved==3?LIGHT:SYSTEM;
    }
    static int theme(Context c){
        int mode=colorMode(c);
        if(mode!=SYSTEM)return mode;
        int night=c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night==android.content.res.Configuration.UI_MODE_NIGHT_YES?DARK:LIGHT;
    }
    static void theme(Context c,int mode){
        if(mode>=SYSTEM && mode<=LIGHT)
            c.getSharedPreferences("appearance",0).edit().putInt("theme",mode).apply();
    }
    // Ignore legacy style IDs while retaining their original preferences for older builds.
    static int style(Context c){return DesignTokens.MIST;}
    static int palette(int style,int theme,int role){return DesignTokens.palette(theme,role);}
    static boolean apple(Context c){return false;}
    static boolean referenceIcons(Context c){return true;}
    static boolean flat(Context c){return true;}
    static int mix(int a,int b,float amount){return android.graphics.Color.rgb(
            Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*amount),
            Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*amount),
            Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*amount));}
    static int lineFor(int style,int theme){return theme==0?0xff3b3c43:0xffe0dfdc;}
    static int titleFor(int style,int theme){return palette(style,theme,3);}
    static int numberFor(int style,int theme){return palette(style,theme,3);}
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
        return radius<=6||radius>=40?radius:radius<=12?10:radius<=18?14:18;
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
