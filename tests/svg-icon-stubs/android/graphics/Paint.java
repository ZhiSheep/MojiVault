package android.graphics;

public final class Paint {
    public static final int ANTI_ALIAS_FLAG=1;
    public enum Align { LEFT,CENTER,RIGHT }
    public Paint(int flags){}
    public void setColor(int color){}
    public void setTypeface(Typeface face){}
    public void setTextSize(float size){}
    public void setTextAlign(Align align){}
    public float ascent(){return -12;}
    public float descent(){return 4;}
}
