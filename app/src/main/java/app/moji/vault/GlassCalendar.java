package app.moji.vault;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Same-window date picker. The Compose content never samples a protected window. */
final class GlassCalendar {
    private static final String OVERLAY_TAG="app.moji.vault.glass-calendar";
    private GlassCalendar() {}

    static void show(Activity activity,View safeSource,LocalDate selected,LocalDate min,LocalDate max,Consumer<LocalDate> onSelected){
        show(activity,safeSource,selected,min,max,onSelected,false);
    }
    static void showLight(Activity activity,LocalDate selected,LocalDate min,LocalDate max,Consumer<LocalDate> onSelected){
        show(activity,null,selected,min,max,onSelected,true);
    }
    private static void show(Activity activity,View safeSource,LocalDate selected,LocalDate min,LocalDate max,Consumer<LocalDate> onSelected,boolean light){
        if(activity.isFinishing()||activity.isDestroyed())return;
        if(min.isAfter(max))throw new IllegalArgumentException("日期范围无效");
        View root=activity.getWindow().getDecorView().findViewById(android.R.id.content);
        if(!(root instanceof FrameLayout))return;
        FrameLayout host=(FrameLayout)root;
        dismiss(activity);
        Modal overlay=new Modal(activity,host);overlay.setTag(OVERLAY_TAG);
        host.addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.suppressSiblings();
        FrameLayout panel=new FrameLayout(activity);panel.setClickable(true);panel.setClipToOutline(true);
        panel.setElevation(Ui.dp(activity,18));
        if(light){android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();background.setColor(0xfffafafa);background.setCornerRadius(Ui.dp(activity,20));panel.setBackground(background);}
        else if(safeSource==null)panel.setBackground(Glass.opaqueSurface(activity,Ui.surface(activity),26));
        else Glass.floating(panel,safeSource,Ui.surface(activity),26,true);
        int width=Math.max(1,Math.min(Ui.dp(activity,374),host.getWidth()-Ui.dp(activity,24)));
        int maxHeight=Math.max(Ui.dp(activity,96),host.getHeight()-Ui.dp(activity,64));
        View content=light?GlassCalendarCompose.createStyled(activity,selected,min,max,maxHeight,1,1,
                value->{overlay.close();onSelected.accept(value);},overlay::close):
                GlassCalendarCompose.create(activity,selected,min,max,maxHeight,
                value->{overlay.close();onSelected.accept(value);},overlay::close);
        panel.addView(content,new FrameLayout.LayoutParams(-1,-2));
        overlay.addView(panel,new FrameLayout.LayoutParams(width,-2,Gravity.CENTER));overlay.requestFocus();
    }
    static boolean dismiss(Activity activity){
        View view=activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG);
        if(view instanceof Modal){((Modal)view).close();return true;}return false;
    }
    static boolean showing(Activity activity){return activity.getWindow().getDecorView().findViewWithTag(OVERLAY_TAG) instanceof Modal;}
    private static final class Modal extends FrameLayout {
        private final FrameLayout host;
        private final View previousFocus;
        private final List<View> siblings=new ArrayList<>();
        private final List<Integer> importance=new ArrayList<>();
        private boolean closed;
        Modal(Activity activity,FrameLayout host){
            super(activity);this.host=host;previousFocus=host.findFocus();
            setBackgroundColor(Color.luminance(Ui.bg(activity))>.42f?0x44000000:0x66000000);
            setClickable(true);setFocusableInTouchMode(true);setContentDescription("关闭日期选择");setAccessibilityPaneTitle("选择日期");
            setOnClickListener(v->close());
        }
        void suppressSiblings(){
            for(int i=0;i<host.getChildCount();i++){
                View sibling=host.getChildAt(i);if(sibling==this)continue;
                siblings.add(sibling);importance.add(sibling.getImportantForAccessibility());
                sibling.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
        }
        @Override public boolean dispatchKeyEvent(KeyEvent event){
            if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){if(event.getAction()==KeyEvent.ACTION_UP)close();return true;}
            return super.dispatchKeyEvent(event);
        }
        void close(){
            if(closed)return;closed=true;
            for(int i=0;i<siblings.size();i++)siblings.get(i).setImportantForAccessibility(importance.get(i));
            ViewParent parent=getParent();if(parent instanceof ViewGroup)((ViewGroup)parent).removeView(this);
            if(previousFocus!=null&&previousFocus.isAttachedToWindow())previousFocus.requestFocus();
        }
        @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();if(!closed)close();}
    }
}
