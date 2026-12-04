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
        chip.setMinimumHeight(Ui.dp(c,48));
        chip.setBackground(Glass.control(c,Ui.mix(Ui.surface(c),Ui.raised(c),.20f),24));
        if(Ui.apple(c))Motion.pressFeedback(chip);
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

    static LinearLayout group(Context c){
        LinearLayout group=Ui.row(c);Ui.pad(group,2,0,2,0);
        group.setBackground(Glass.surface(c,Ui.mix(Ui.surface(c),Ui.raised(c),.20f),25));
        return group;
    }
    static ToolIcon action(LinearLayout group,String glyph,String description,Runnable click){
        Context c=group.getContext();ToolIcon button=new ToolIcon(c,glyph,Ui.fg(c),19);
        Ui.interactive(button,android.graphics.Color.TRANSPARENT,22);button.setContentDescription(description);
        button.setTooltipText(description);button.setOnClickListener(v->click.run());group.addView(button,new LinearLayout.LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));return button;
    }
}
