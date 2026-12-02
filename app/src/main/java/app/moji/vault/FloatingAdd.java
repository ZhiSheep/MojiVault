package app.moji.vault;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import java.util.function.Consumer;

/** Shared lower-right creation control, inset-aware and safe for protected windows. */
final class FloatingAdd {
    private FloatingAdd(){}
    static View attach(Activity activity,FrameLayout root,View scrollLayer,String description,Consumer<View> onClick){
        int size=Ui.dp(activity,60);FrameLayout plus=new FrameLayout(activity);plus.setContentDescription(description);plus.setFocusable(true);plus.setElevation(Ui.dp(activity,10));
        if(Ui.style(activity)==1)Ui.interactive(plus,Ui.action(activity),23);else Glass.dock(plus,scrollLayer,Ui.action(activity),31);
        ToolIcon glyph=new ToolIcon(activity,"plus",Ui.onAction(activity),27);glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        plus.addView(glyph,new FrameLayout.LayoutParams(Ui.dp(activity,34),Ui.dp(activity,34),Gravity.CENTER));
        FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(size,size,Gravity.END|Gravity.BOTTOM);
        position.setMarginEnd(Ui.dp(activity,18));position.bottomMargin=Ui.dp(activity,18);root.addView(plus,position);
        Motion.pressFeedback(plus);
        plus.setOnClickListener(v->onClick.accept(plus));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            android.view.WindowInsets in=root.getRootWindowInsets();boolean keyboard=in!=null&&in.isVisible(android.view.WindowInsets.Type.ime());
            int visibility=keyboard?View.GONE:View.VISIBLE;if(plus.getVisibility()!=visibility)plus.setVisibility(visibility);
            int margin=Ui.dp(activity,18)+Math.max(0,(r-l-Ui.dp(activity,820))/2);FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)plus.getLayoutParams();
            if(p.getMarginEnd()!=margin){p.setMarginEnd(margin);plus.setLayoutParams(p);}
        });
        return plus;
    }
}
