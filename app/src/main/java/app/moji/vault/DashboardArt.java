package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The forms on the dashboard and theme picker use the active palette. */
final class DashboardArt extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int theme;
    DashboardArt(Context c,int theme){
        super(c);this.theme=theme;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private void rect(Canvas c,float x,float y,float r,float b,float radius,int color){
        paint.setColor(color);c.drawRoundRect(x,y,r,b,radius,radius,paint);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int height=MeasureSpec.getMode(heightSpec)==MeasureSpec.EXACTLY?MeasureSpec.getSize(heightSpec):0;
        setMeasuredDimension(MeasureSpec.getSize(widthSpec),height);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight();
        int style=Ui.style(getContext());
        int bg=Ui.palette(style,theme,0),surface=Ui.palette(style,theme,1),raised=Ui.palette(style,theme,2);
        int ink=Ui.palette(style,theme,3),muted=Ui.palette(style,theme,4),accent=Ui.palette(style,theme,5);
        c.save();c.scale(w/80f,h/55f);
        rect(c,0,0,80,55,13,bg);rect(c,4,5,14,50,4,raised);rect(c,6,9,12,15,2,accent);
        for(int i=0;i<3;i++)rect(c,6,22+6*i,12,24+6*i,1,muted);
        rect(c,20,8,42,11,1.5f,ink);
        rect(c,19,17,50,46,6,surface);int[] heights={6,13,10,19,16};
        for(int i=0;i<5;i++)rect(c,22+i*5,41-heights[i],25+i*5,41,1.3f,accent);
        for(int i=0;i<3;i++)rect(c,55,22+i*7,i==2?67:73,25+i*7,1.5f,i==0?muted:raised);
        c.restore();
    }
}
