package app.moji.vault;

import android.view.ViewTreeObserver;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Anchored menu drawn within its owner's window; never captures a WebView or secure window. */
final class GlassMenu {
    private static final String OVERLAY_TAG="app.moji.vault.glass-menu";
    private final Activity activity;
    private final View anchor,safeSource;
    private final List<Item> items=new ArrayList<>();
    private String title="";
    private boolean wrapLabels;
    private int background,surface,raised,foreground,muted;

    private static final class Item {
        final String icon,label;
        final Runnable action;
        Item(String icon,String label,Runnable action){this.icon=icon;this.label=label;this.action=action;}
    }
    GlassMenu(Activity activity,View anchor,View safeSource){
        this.activity=activity;this.anchor=anchor;this.safeSource=safeSource;
        background=Ui.bg(activity);surface=Ui.surface(activity);raised=Ui.raised(activity);foreground=Ui.fg(activity);muted=Ui.mutedColor(activity);
    }
    GlassMenu palette(int background,int surface,int foreground,int muted){
        this.background=background;this.surface=surface;this.foreground=foreground;this.muted=muted;
        raised=Color.luminance(background)>.42f?0xffeaeaea:0xff303030;return this;
    }
    GlassMenu title(String title){this.title=title;return this;}
    GlassMenu wrapLabels(){wrapLabels=true;return this;}
    GlassMenu item(String icon,String label,Runnable action){items.add(new Item(icon,label,action));return this;}

    void show(){
        if(items.isEmpty()||!anchor.isAttachedToWindow()||activity.isFinishing()||activity.isDestroyed())return;
        View window=anchor.getRootView();View container=window.findViewById(android.R.id.content);
        if(!(container instanceof FrameLayout))return;
        FrameLayout host=(FrameLayout)container;
        View previous=host.findViewWithTag(OVERLAY_TAG);
        if(previous instanceof Overlay)((Overlay)previous).close();
        Overlay overlay=new Overlay(activity,anchor,host,background,surface,raised,foreground,muted);overlay.setTag(OVERLAY_TAG);
        host.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        overlay.populate(safeSource,title,items,wrapLabels);
    }
    static boolean dismiss(Activity activity){
        View view=activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG);
        if(view instanceof Overlay){((Overlay)view).close();return true;}
        return false;
    }
    static boolean showing(Activity activity){return activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG) instanceof Overlay;}

    private static final class Overlay extends FrameLayout {
        private final Activity activity;
        private final View anchor;
        private final FrameLayout host;
        private final int surface,raised,foreground,muted;
        private final List<View> siblings=new ArrayList<>();
        private final List<Integer> importance=new ArrayList<>();
        private FrameLayout panel;
        private int preferredWidth,naturalHeight,lastX,lastY;
        private boolean closed,closing,revealed;
        private final ViewTreeObserver.OnGlobalLayoutListener reposition=this::placeAndReveal;
        private Runnable afterClose;

        Overlay(Activity activity,View anchor,FrameLayout host,int background,int surface,int raised,int foreground,int muted){
            super(activity);this.activity=activity;this.anchor=anchor;this.host=host;
            this.surface=surface;this.raised=raised;this.foreground=foreground;this.muted=muted;
            setBackgroundColor(Color.luminance(background)>.42f?0x12000000:0x30000000);
            if(Motion.enabled())setAlpha(0f);
            setClickable(true);setFocusableInTouchMode(true);setContentDescription("关闭菜单");
            setOnClickListener(v->closeAnimated(null));setAccessibilityPaneTitle("操作菜单");
        }
        private int d(int n){return Ui.dp(activity,n);}
        void populate(View source,String heading,List<Item> items,boolean wrapLabels){
            for(int i=0;i<host.getChildCount();i++){
                View sibling=host.getChildAt(i);if(sibling==this)continue;
                siblings.add(sibling);importance.add(sibling.getImportantForAccessibility());
                sibling.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
            panel=new FrameLayout(activity);panel.setClickable(true);panel.setClipToOutline(true);panel.setElevation(d(15));
            int tint=Ui.mix(surface,raised,.22f);
            Glass.floating(panel,source,tint,24,true);
            int maxHeight=Math.max(d(96),host.getHeight()-d(32));
            int desiredWidth=d(224);
            android.text.TextPaint measure=new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            measure.setTextSize(15*getResources().getDisplayMetrics().scaledDensity);
            String[] icons=new String[items.size()],labels=new String[items.size()];
            for(int i=0;i<items.size();i++){
                Item item=items.get(i);icons[i]=item.icon;labels[i]=item.label;
                desiredWidth=Math.max(desiredWidth,(int)Math.ceil(android.text.Layout.getDesiredWidth(item.label,measure))+d(72));
            }
            if(!heading.isEmpty())desiredWidth=Math.max(desiredWidth,(int)Math.ceil(android.text.Layout.getDesiredWidth(heading,measure))+d(36));
            View contents=GlassMenuCompose.create(activity,heading,icons,labels,foreground,muted,maxHeight,wrapLabels,
                    index->{if(index>=0&&index<items.size())closeAnimated(items.get(index).action);});
            panel.addView(contents,new FrameLayout.LayoutParams(-1,-2));
            int cap=activity.getResources().getConfiguration().fontScale>=1.3f?host.getWidth()-d(24):d(256);
            int width=Math.max(1,Math.min(Math.min(desiredWidth,cap),host.getWidth()-d(24)));
            FrameLayout.LayoutParams size=new FrameLayout.LayoutParams(width,-2,Gravity.TOP|Gravity.LEFT);
            preferredWidth=width;panel.setAlpha(0f);addView(panel,size);requestFocus();
            getViewTreeObserver().addOnGlobalLayoutListener(reposition);
            panel.post(this::placeAndReveal);
        }
        private void placeAndReveal(){
            if(closing)return;
            if(closed||!anchor.isAttachedToWindow()){close();return;}
            if(panel.getWidth()==0||panel.getHeight()==0)return;
            int[] a=new int[2],h=new int[2];anchor.getLocationOnScreen(a);host.getLocationOnScreen(h);
            Rect visible=new Rect();host.getWindowVisibleDisplayFrame(visible);
            int left=Math.max(d(8),visible.left-h[0]+d(8));
            int right=Math.min(getWidth()-d(8),visible.right-h[0]-d(8));
            int top=Math.max(d(8),visible.top-h[1]+d(8));
            int bottom=Math.min(getHeight()-d(8),visible.bottom-h[1]-d(8));
            if(right<=left){left=d(8);right=getWidth()-d(8);}
            if(bottom<=top){top=d(8);bottom=getHeight()-d(8);}
            int anchorRight=a[0]-h[0]+anchor.getWidth(),anchorTop=a[1]-h[1];
            int gap=d(8);
            int aboveSpace=anchorTop-gap-top;
            int belowSpace=bottom-anchorTop-anchor.getHeight()-gap;
            int available=Math.max(aboveSpace,belowSpace);
            int heightLimit=available>=d(104)?Math.min(bottom-top,available):bottom-top;
            int widthLimit=Math.max(1,Math.min(preferredWidth,right-left));
            LayoutParams params=(LayoutParams)panel.getLayoutParams();
            if(naturalHeight==0)naturalHeight=panel.getHeight();
            int desiredHeight=naturalHeight>heightLimit?Math.max(1,heightLimit):LayoutParams.WRAP_CONTENT;
            if(params.width!=widthLimit||params.height!=desiredHeight){
                params.width=widthLimit;params.height=desiredHeight;panel.setLayoutParams(params);return;
            }
            int x=Math.max(left,Math.min(anchorRight-panel.getWidth(),right-panel.getWidth()));
            int above=anchorTop-d(8)-panel.getHeight();
            int below=anchorTop+anchor.getHeight()+d(8);
            boolean useAbove=above>=top || (below+panel.getHeight()>bottom && aboveSpace>belowSpace);
            int y=Math.max(top,Math.min(useAbove?above:below,bottom-panel.getHeight()));
            float anchorCenterX=a[0]-h[0]+anchor.getWidth()/2f;
            float anchorCenterY=anchorTop+anchor.getHeight()/2f;
            if(revealed && x==lastX && y==lastY)return;
            lastX=x;lastY=y;
            if(revealed)panel.animate().cancel();
            panel.setX(x);panel.setY(y);
            panel.setPivotX(Math.max(0,Math.min(panel.getWidth(),anchorCenterX-x)));
            panel.setPivotY(useAbove?panel.getHeight():0);
            if(revealed){panel.setScaleX(1f);panel.setScaleY(1f);return;}
            revealed=true;
            if(Motion.enabled()){
                panel.setAlpha(1f);
                animate().alpha(1f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
                panel.setScaleX(.97f);panel.setScaleY(.97f);
                float restingY=panel.getTranslationY();
                float shift=(anchorCenterY-(useAbove?y+panel.getHeight():y))*.18f;
                panel.setTranslationY(restingY+Math.max(-d(6),Math.min(d(6),shift)));
                panel.animate().scaleX(1f).scaleY(1f).translationY(restingY).setDuration(220).setInterpolator(Motion.EASE_OUT).start();
            }else{setAlpha(1f);panel.setAlpha(1f);}
        }
        @Override public boolean dispatchKeyEvent(KeyEvent event){
            if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){if(event.getAction()==KeyEvent.ACTION_UP)closeAnimated(null);return true;}
            return super.dispatchKeyEvent(event);
        }
        private void closeAnimated(Runnable action){
            if(closed||closing)return;
            closing=true;afterClose=action;
            Runnable finish=()->{
                Runnable next=afterClose;afterClose=null;close();
                if(next!=null&&!activity.isFinishing()&&!activity.isDestroyed())next.run();
            };
            if(panel==null||!isAttachedToWindow()||!Motion.enabled()){finish.run();return;}
            panel.animate().cancel();animate().cancel();
            panel.animate().scaleX(.97f).scaleY(.97f).setDuration(150).setInterpolator(Motion.EASE_OUT).start();
            animate().alpha(0f).setDuration(150).setInterpolator(Motion.EASE_OUT).withEndAction(finish).start();
        }
        void close(){
            if(closed)return;closed=true;
            if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnGlobalLayoutListener(reposition);
            afterClose=null;if(panel!=null)panel.animate().cancel();animate().cancel();
            for(int i=0;i<siblings.size();i++)siblings.get(i).setImportantForAccessibility(importance.get(i));
            ViewParent parent=getParent();if(parent instanceof ViewGroup)((ViewGroup)parent).removeView(this);
            if(anchor.isAttachedToWindow())anchor.requestFocus();
        }
        @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();if(!closed)close();}
    }
}
