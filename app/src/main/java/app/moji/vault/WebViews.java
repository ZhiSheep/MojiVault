package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native parts of the address bar, bookmark grid and the photographic start page. */
final class WebViews {
    static final String EARTHRISE="https://images.nasa.gov/details/as08-14-2383";

    static ImageView icon(Context c,int image,int color) {
        ImageView v=new ImageView(c);
        v.setImageResource(image);v.setImageTintList(ColorStateList.valueOf(color));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    static View action(Context c,int image,String name,int color,int fill,Runnable run) {
        FrameLayout hit=new FrameLayout(c);hit.setContentDescription(name);
        hit.setBackground(Glass.control(c,fill,23));hit.setFocusable(true);hit.setOnClickListener(v->run.run());hit.setTooltipText(name);
        if(Ui.apple(c))Motion.pressFeedback(hit);
        ImageView art=icon(c,image,color);
        hit.addView(art,new FrameLayout.LayoutParams(Ui.dp(c,21),Ui.dp(c,21),Gravity.CENTER));
        return hit;
    }

    static LinearLayout pill(Context c,int image,String name,Runnable run) {
        LinearLayout v=Ui.row(c);v.setBackground(Glass.control(c,Ui.raised(c),24));v.setFocusable(true);Ui.pad(v,13,0,14,0);v.setMinimumHeight(Ui.dp(c,45));
        if(Ui.apple(c))Motion.pressFeedback(v);
        v.addView(icon(c,image,Ui.fg(c)),new LinearLayout.LayoutParams(Ui.dp(c,17),Ui.dp(c,17)));
        TextView t=Ui.label(c,name,14,true);Ui.pad(t,6,0,0,0);v.addView(t);
        v.setContentDescription(name);v.setOnClickListener(x->run.run());return v;
    }

    static LinearLayout field(Context c,EditText edit,int glyph,Runnable submit) {
        LinearLayout bar=Ui.row(c);int radius=submit==null?19:24;
        Ui.pad(bar,14,4,5,4);
        bar.setBackground(Ui.apple(c)?Ui.shape(c,Ui.raised(c),12):Glass.surface(c,Ui.surface(c),radius));
        bar.addView(icon(c,glyph,Ui.mutedColor(c)),new LinearLayout.LayoutParams(Ui.dp(c,22),Ui.dp(c,22)));
        edit.setBackground(null);Ui.pad(edit,10,6,5,6);edit.setMinHeight(Ui.dp(c,48));edit.setSingleLine();
        bar.addView(edit,new LinearLayout.LayoutParams(0,-2,1));
        if(submit!=null)bar.addView(action(c,R.drawable.koboyo_arrow_right,"打开网址",Ui.onAction(c),Ui.action(c),submit),
                new LinearLayout.LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
        edit.setOnFocusChangeListener((v,focused)->{
            if(focused){
                GradientDrawable rim=outline(c,Color.TRANSPARENT,Ui.accent(c),radius);
                bar.setForeground(rim);
            }else bar.setForeground(null);
        });
        bar.setOnClickListener(v->{edit.requestFocus();((android.view.inputmethod.InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(edit,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);});
        bar.setFocusable(false);return bar;
    }

    static GradientDrawable outline(Context c,int fill,int line,int radius) {
        GradientDrawable d=Ui.shape(c,fill,radius);d.setStroke(Ui.dp(c,1),line);return d;
    }

    static View feature(Activity a,Runnable open) {
        // The photograph fills the card without contributing its source image's intrinsic height.
        FrameLayout card=new FrameLayout(a){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                View copy=getChildAt(getChildCount()-1);
                copy.measure(widthSpec,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                int height=Math.max(getMinimumHeight(),copy.getMeasuredHeight());
                super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        };
        card.setBackground(outline(a,0xff07090b,0xff36393d,25));
        card.setClipToOutline(true);card.setMinimumHeight(Ui.dp(a,202));
        LinearLayout composition=Ui.row(a);
        composition.addView(new View(a),new LinearLayout.LayoutParams(0,1,.28f));
        ImageView image=new ImageView(a);image.setImageResource(R.drawable.web_earthrise);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        composition.addView(image,new LinearLayout.LayoutParams(0,-1,.72f));
        card.addView(composition,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(a);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff07090b,0xff07090b,0xee07090b,0x5507090b,0x0007090b,0x0007090b}));
        card.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout copy=Ui.column(a);Ui.pad(copy,21,20,16,19);
        LinearLayout byline=Ui.row(a);byline.addView(icon(a,R.drawable.web_orbit,0xffcbd1d8),new LinearLayout.LayoutParams(Ui.dp(a,16),Ui.dp(a,16)));
        TextView source=Ui.label(a,"NASA 影像档案",13,true);source.setTextColor(0xffcbd1d8);Ui.pad(source,6,0,0,0);byline.addView(source);copy.addView(byline);
        TextView title=Ui.label(a,"从月球，\n看地球升起",25,true);title.setTextColor(Color.WHITE);title.setTypeface(Typeface.create("serif",Typeface.BOLD));
        title.setLineSpacing(Ui.dp(a,1),1f);Ui.add(copy,title,11);
        LinearLayout link=Ui.row(a);TextView text=Ui.label(a,"查看影像",13,true);text.setTextColor(0xfff1f2f4);
        link.addView(text);LinearLayout.LayoutParams end=new LinearLayout.LayoutParams(Ui.dp(a,17),Ui.dp(a,17));end.setMarginStart(Ui.dp(a,6));link.addView(icon(a,R.drawable.koboyo_arrow_right,0xfff1f2f4),end);Ui.add(copy,link,13);
        card.addView(copy,new FrameLayout.LayoutParams(-1,-2,Gravity.START|Gravity.CENTER_VERTICAL));
        card.setForeground(new RippleDrawable(ColorStateList.valueOf(0x2effffff),null,Ui.shape(a,Color.WHITE,25)));
        card.setFocusable(true);card.setContentDescription("从月球，看地球升起，查看 NASA 影像档案");card.setOnClickListener(v->open.run());return card;
    }

    static TextView single(Context c,String text,int sp,boolean bold) {
        TextView t=Ui.label(c,text,sp,bold);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }

    private WebViews() {}
}
