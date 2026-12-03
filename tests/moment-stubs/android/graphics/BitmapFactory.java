package android.graphics;

public final class BitmapFactory {
    public static final class Options {public boolean inJustDecodeBounds;public int outWidth,outHeight,inSampleSize;}
    public static Bitmap decodeByteArray(byte[] data,int offset,int length,Options options){
        boolean valid=length>0&&data[offset]!=0;
        if(options.inJustDecodeBounds){options.outWidth=valid?2400:-1;options.outHeight=valid?1600:-1;return null;}
        return valid?new Bitmap(data[offset]):null;
    }
}
