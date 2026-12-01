package app.moji.vault;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.Insets;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.view.WindowInsetsController;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class ReaderViews {
    static void fit(Activity activity, View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets area = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(area.left, area.top, area.right, area.bottom);
            return WindowInsets.CONSUMED;
        });
        activity.setContentView(root);
        activity.getWindow().setDecorFitsSystemWindows(false);
        root.requestApplyInsets();
    }

    static boolean light(int color) { return Color.luminance(color) > 0.42f; }

    static void chrome(Activity activity, View root, int color) {
        root.setBackgroundColor(color);
        activity.getWindow().setStatusBarColor(color);
        activity.getWindow().setNavigationBarColor(color);
        activity.getWindow().setNavigationBarContrastEnforced(false);
        WindowInsetsController controller=activity.getWindow().getDecorView().getWindowInsetsController();
        int modes=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(controller!=null)controller.setSystemBarsAppearance(light(color)?modes:0,modes);
    }

    static void pill(Activity activity, TextView control, int surface, int ink) {
        control.setBackground(Glass.control(activity,surface,30));
        control.setTextColor(ink);
        control.setGravity(android.view.Gravity.CENTER);
        control.setTextSize(14);
        control.setAllCaps(false);
        control.setSingleLine(true);
    }

    static void dispose(WebView web) {
        if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
        web.destroy();
    }

    static View recovery(Activity activity,int color,String title,String detail,
                         String primary,Runnable retry,String secondary,Runnable alternative) {
        boolean light=light(color);
        int ink=light?0xff202124:0xfff5f6f8;
        int muted=light?0xff52565e:0xffb7bbc3;
        int surface=light?0xffeff0f3:0xff303236;
        ScrollView scroll=new ScrollView(activity);
        scroll.setAccessibilityPaneTitle(title);
        scroll.setBackgroundColor(color);
        scroll.setFillViewport(true);
        LinearLayout area=new LinearLayout(activity);
        area.setOrientation(LinearLayout.VERTICAL);
        area.setGravity(Gravity.CENTER);
        int margin=dp(activity,24);
        area.setPadding(margin,margin,margin,margin);
        scroll.addView(area);
        LinearLayout panel=new LinearLayout(activity) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                int width=Math.min(MeasureSpec.getSize(widthSpec),dp(activity,392));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),heightSpec);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        area.addView(panel,new LinearLayout.LayoutParams(-1,-2));

        ImageView mark=new ImageView(activity);
        mark.setImageResource(R.drawable.web_globe);mark.setImageTintList(ColorStateList.valueOf(ink));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        panel.addView(mark,new LinearLayout.LayoutParams(dp(activity,52),dp(activity,52)));
        TextView heading=new TextView(activity);
        heading.setText(title);
        heading.setTextColor(ink);
        heading.setTextSize(26);
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0,dp(activity,22),0,0);
        panel.addView(heading);
        TextView text=new TextView(activity);
        text.setText(detail);
        text.setTextColor(muted);
        text.setTextSize(16);
        text.setLineSpacing(dp(activity,2),1f);
        text.setPadding(0,dp(activity,9),0,dp(activity,24));
        panel.addView(text);
        recoveryButton(activity,panel,primary,retry,0xff235fc2,Color.WHITE,0);
        recoveryButton(activity,panel,secondary,alternative,surface,ink,10);
        return scroll;
    }

    private static void recoveryButton(Activity activity,LinearLayout parent,String label,Runnable onClick,
                                       int surface,int ink,int topMargin){
        Button button=new Button(activity);
        pill(activity,button,surface,ink);
        button.setSingleLine(false);
        button.setTextSize(16);
        button.setMinHeight(dp(activity,52));
        button.setPadding(dp(activity,16),dp(activity,12),dp(activity,16),dp(activity,12));
        button.setText(label);
        button.setOnClickListener(v->onClick.run());
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);
        size.topMargin=dp(activity,topMargin);
        parent.addView(button,size);
    }

    static int dp(Activity activity, int value) {
        return Math.round(activity.getResources().getDisplayMetrics().density * value);
    }

    private ReaderViews() {}
}
