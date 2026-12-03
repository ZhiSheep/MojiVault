package android.graphics;

public final class Canvas {
    public static int rectangles,texts;
    public Canvas(Bitmap bitmap){rectangles=0;texts=0;}
    public void translate(float x,float y){}
    public void scale(float x,float y){}
    public void drawRoundRect(float l,float t,float r,float b,float rx,float ry,Paint paint){rectangles++;}
    public void drawText(String text,float x,float y,Paint paint){texts++;}
}
