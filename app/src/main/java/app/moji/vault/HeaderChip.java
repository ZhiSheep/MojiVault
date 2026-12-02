package app.moji.vault;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A compact, clearly labelled action or current-scope control. */
final class HeaderChip {
    private HeaderChip(){}

    static LinearLayout create(Context c,String glyph,String title,boolean dropdown,String description){
        LinearLayout chip=Ui.row(c);chip.setGravity(Gravity.CENTER);Ui.pad(chip,11,0,11,0);
        chip.setMinimumHeight(Ui.dp(c,44));
        chip.setBackground(Glass.control(c,Ui.mix(Ui.surface(c),Ui.raised(c),.20f),24));
        chip.setContentDescription(description);chip.setFocusable(true);
        if(glyph!=null&&!glyph.isEmpty()){
            ToolIcon icon=new ToolIcon(c,glyph,Ui.fg(c),17);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(icon,new LinearLayout.LayoutParams(Ui.dp(c,20),Ui.dp(c,24)));
        }
        if(title!=null&&!title.isEmpty()){
            TextView text=Ui.label(c,title,13,true);text.setSingleLine();text.setEllipsize(TextUtils.TruncateAt.END);
            text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);if(chip.getChildCount()>0)p.setMarginStart(Ui.dp(c,6));chip.addView(text,p);
        }
        if(dropdown){
            ToolIcon arrow=new ToolIcon(c,"chevron-down",Ui.mutedColor(c),14);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(Ui.dp(c,16),Ui.dp(c,22));p.setMarginStart(Ui.dp(c,4));chip.addView(arrow,p);
        }
        return chip;
    }
}
