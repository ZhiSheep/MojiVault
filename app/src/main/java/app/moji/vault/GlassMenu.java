package app.moji.vault;

import android.animation.ValueAnimator;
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
        overlay.populate(safeSource,title,items);
    }
    static boolean dismiss(Activity activity){
        View view=activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG);
        if(view instanceof Overlay){((Overlay)view).close();return true;}
        return false;
    }

    private static final class Overlay extends FrameLayout {
        private final Activity activity;
        private final View anchor;
        private final FrameLayout host;
        private final int surface,raised,foreground,muted;
        private final List<View> siblings=new ArrayList<>();
        private final List<Integer> importance=new ArrayList<>();
        private FrameLayout panel;
        private boolean closed,closing;
        private Runnable afterClose;

        Overlay(Activity activity,View anchor,FrameLayout host,int background,int surface,int raised,int foreground,int muted){
            super(activity);this.activity=activity;this.anchor=anchor;this.host=host;
            this.surface=surface;this.raised=raised;this.foreground=foreground;this.muted=muted;
            setBackgroundColor(Color.luminance(background)>.42f?0x12000000:0x30000000);
            setClickable(true);setFocusableInTouchMode(true);setContentDescription("关闭菜单");
            setOnClickListener(v->closeAnimated(null));setAccessibilityPaneTitle("操作菜单");
        }
        private int d(int n){return Ui.dp(activity,n);}
        void populate(View source,String heading,List<Item> items){
            for(int i=0;i<host.getChildCount();i++){
                View sibling=host.getChildAt(i);if(sibling==this)continue;
                siblings.add(sibling);importance.add(sibling.getImportantForAccessibility());
                sibling.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
            panel=new FrameLayout(activity);panel.setClickable(true);panel.setClipToOutline(true);panel.setElevation(d(15));
            int tint=Ui.mix(surface,raised,.22f);
            Glass.floating(panel,source,tint,24,true);
            int maxHeight=Math.max(d(96),host.getHeight()-d(32));
            ScrollView scroll=new ScrollView(activity){
                @Override protected void onMeasure(int width,int height){
                    super.onMeasure(width,MeasureSpec.makeMeasureSpec(maxHeight,MeasureSpec.AT_MOST));
                }
            };
            scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(false);
            LinearLayout list=Ui.column(activity);Ui.pad(list,6,6,6,6);scroll.addView(list);
            if(!heading.isEmpty()){
                TextView label=Ui.label(activity,heading,12,true);label.setTextColor(muted);
                Ui.pad(label,12,8,12,6);label.setAccessibilityHeading(true);list.addView(label,new LinearLayout.LayoutParams(-1,-2));
            }
            for(Item item:items){
                LinearLayout row=Ui.row(activity);Ui.pad(row,11,7,11,7);row.setMinimumHeight(d(50));
                Ui.interactive(row,Color.TRANSPARENT,16);row.setContentDescription(item.label);
                ToolIcon icon=new ToolIcon(activity,item.icon,foreground,19);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(icon,new LinearLayout.LayoutParams(d(28),d(30)));
                TextView label=Ui.label(activity,item.label,15,true);label.setTextColor(foreground);Ui.pad(label,9,0,0,0);
                label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                row.setOnClickListener(v->closeAnimated(item.action));list.addView(row,new LinearLayout.LayoutParams(-1,-2));
            }
            panel.addView(scroll,new FrameLayout.LayoutParams(-1,-2));
            int width=Math.max(1,Math.min(d(288),host.getWidth()-d(24)));
            FrameLayout.LayoutParams size=new FrameLayout.LayoutParams(width,-2,Gravity.TOP|Gravity.LEFT);
            panel.setAlpha(0f);addView(panel,size);requestFocus();
            panel.post(()->placeAndReveal());
        }
        private void placeAndReveal(){
            if(closed||!anchor.isAttachedToWindow()||getWidth()==0||getHeight()==0){close();return;}
            int[] a=new int[2],h=new int[2];anchor.getLocationOnScreen(a);host.getLocationOnScreen(h);
            Rect visible=new Rect();host.getWindowVisibleDisplayFrame(visible);
            int left=Math.max(d(8),visible.left-h[0]+d(8));
            int right=Math.min(getWidth()-d(8),visible.right-h[0]-d(8));
            int top=Math.max(d(8),visible.top-h[1]+d(8));
            int bottom=Math.min(getHeight()-d(8),visible.bottom-h[1]-d(8));
            if(right-left<panel.getWidth()){left=d(8);right=getWidth()-d(8);}
            if(bottom<=top){top=d(8);bottom=getHeight()-d(8);}
            int anchorRight=a[0]-h[0]+anchor.getWidth(),anchorTop=a[1]-h[1];
            int x=Math.max(left,Math.min(anchorRight-panel.getWidth(),right-panel.getWidth()));
            int above=anchorTop-d(8)-panel.getHeight();
            int below=anchorTop+anchor.getHeight()+d(8);
            boolean useAbove=above>=top||below+panel.getHeight()>bottom;
            int y=Math.max(top,Math.min(useAbove?above:below,bottom-panel.getHeight()));
            panel.setX(x);panel.setY(y);panel.setPivotX(panel.getWidth());panel.setPivotY(useAbove?panel.getHeight():0);
            if(ValueAnimator.areAnimatorsEnabled()){
                panel.setScaleX(.97f);panel.setScaleY(.97f);
                panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
            }else panel.setAlpha(1f);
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
            panel.animate().cancel();
            panel.animate().alpha(0f).scaleX(.98f).scaleY(.98f).setDuration(120).setInterpolator(Motion.EASE_OUT).withEndAction(finish).start();
            animate().alpha(0f).setDuration(120).setInterpolator(Motion.EASE_OUT).start();
        }
        void close(){
            if(closed)return;closed=true;
            afterClose=null;if(panel!=null)panel.animate().cancel();animate().cancel();
            for(int i=0;i<siblings.size();i++)siblings.get(i).setImportantForAccessibility(importance.get(i));
            ViewParent parent=getParent();if(parent instanceof ViewGroup)((ViewGroup)parent).removeView(this);
            if(anchor.isAttachedToWindow())anchor.requestFocus();
        }
        @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();if(!closed)close();}
    }
}
