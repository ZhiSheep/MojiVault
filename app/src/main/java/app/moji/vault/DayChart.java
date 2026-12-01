package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Displays all 24 local hours, including truly empty time intervals. */
final class DayChart extends View {
    private final int[] bins=new int[8];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int max;
    private final float density;
    DayChart(Context c){super(c);density=c.getResources().getDisplayMetrics().density;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void hours(int[] hours){
        java.util.Arrays.fill(bins,0);max=0;
        for(int i=0;i<hours.length&&i<24;i++){int slot=i/3;bins[slot]+=hours[i];max=Math.max(max,bins[slot]);}
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        Context c=getContext();int left=0,right=getWidth();float base=getHeight()-14*density,height=Math.max(0,base-2*density);
        float step=(right-left)/(float)bins.length;paint.setStrokeWidth(density);
        paint.setColor(Ui.mix(Ui.surface(c),Ui.accent(c),.21f));
        for(int i=0;i<3;i++){float y=base-i*height*.49f;canvas.drawLine(left,y,right,y,paint);}
        for(int i=0;i<bins.length;i++){
            float x=left+i*step+step*.13f;
            float bar=max>0?height*bins[i]/max:0;
            paint.setColor(bins[i]==0?Ui.mix(Ui.surface(c),Ui.accent(c),.30f):bins[i]==max?Ui.accent(c):Ui.mix(Ui.surface(c),Ui.accent(c),.64f));
            canvas.drawRoundRect(x,base-Math.max(2*density,bar),x+step*.70f,base,2*density,2*density,paint);
        }
        paint.setColor(Ui.mutedColor(c));paint.setTextSize(9*density);paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("00 时",left,getHeight()-2*density,paint);paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("24 时",right,getHeight()-2*density,paint);
    }
}
