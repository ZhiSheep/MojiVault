package android.graphics;

public final class BitmapFactory {
    public static final class Options {public boolean inJustDecodeBounds;public int outWidth,outHeight,inSampleSize;}
    public static Bitmap decodeByteArray(byte[] data,int offset,int length,Options options){
        boolean png=length>=8&&data[offset]=='P'&&data[offset+1]=='N'&&data[offset+2]=='G';
        int w=png?((data[offset+4]&255)<<8)|(data[offset+5]&255):-1;
        int h=png?((data[offset+6]&255)<<8)|(data[offset+7]&255):-1;
        if(options.inJustDecodeBounds){options.outWidth=w;options.outHeight=h;return null;}
        if(w<1||h<1)return null;int factor=Math.max(1,options.inSampleSize);
        w=Math.max(1,w/factor);h=Math.max(1,h/factor);
        int[] pixels=new int[w*h];pixels[0]=0xff000000;
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    }
}
