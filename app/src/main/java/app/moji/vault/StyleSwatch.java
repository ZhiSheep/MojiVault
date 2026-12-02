package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** Small, content-free preview of the two independent interface styles. */
final class StyleSwatch extends View {
    private final boolean glass;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    StyleSwatch(Context context,boolean glass){super(context);this.glass=glass;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas canvas){
        canvas.save();canvas.scale(getWidth()/72f,getHeight()/50f);
        boolean light=Color.luminance(Ui.bg(getContext()))>.42f;
        int bg=light?0xffe9e9e9:0xff343434,surface=light?0xffffffff:0xff202020,ink=light?0xff3e3e3e:0xffdedede;
        paint.setColor(bg);canvas.drawRoundRect(0,0,72,50,glass?12:6,glass?12:6,paint);
        if(glass){
            paint.setShader(new LinearGradient(4,4,68,46,light?0xfffcfcfc:0xff555555,light?0xffdddddd:0xff242424,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(4,4,68,46,10,10,paint);paint.setShader(null);
            paint.setColor(light?0xffb9b9b9:0xffbfbfbf);canvas.drawRoundRect(12,13,36,16,2,2,paint);
            paint.setColor(ink);canvas.drawRoundRect(12,22,48,26,2,2,paint);
            paint.setColor(light?0xffc6c6c6:0xff858585);canvas.drawRoundRect(12,33,60,39,3,3,paint);
        }else{
            paint.setColor(surface);canvas.drawRoundRect(4,4,68,46,4,4,paint);
            paint.setColor(ink);canvas.drawRect(11,11,16,16,paint);canvas.drawRect(21,12,57,14,paint);
            paint.setAlpha(100);canvas.drawRect(11,23,57,24,paint);canvas.drawRect(11,31,51,32,paint);canvas.drawRect(11,39,59,40,paint);paint.setAlpha(255);
        }
        canvas.restore();
    }
}
