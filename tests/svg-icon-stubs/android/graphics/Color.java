package android.graphics;

public final class Color {
    public static final int BLACK=0xff000000;
    public static int parseColor(String value){
        if("black".equals(value))return BLACK;
        if("white".equals(value))return 0xffffffff;
        return (int)(0xff000000L|Long.parseLong(value.substring(1),16));
    }
}
