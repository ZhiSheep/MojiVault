package app.moji.vault;

import android.graphics.Bitmap;

/** Reject transparent/imperceptible images before they replace the fallback icon. */
final class SiteIconVisibility {
    private SiteIconVisibility(){}
    static boolean visible(Bitmap bitmap){
        if(bitmap==null)return false;
        try{
            int width=bitmap.getWidth(),height=bitmap.getHeight();
            if(width<1||height<1||width>128||height>128)return false;
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)
                if((bitmap.getPixel(x,y)>>>24)>=8)return true;
        }catch(RuntimeException unavailable){return false;}
        return false;
    }
    static Bitmap usable(Bitmap bitmap){
        if(visible(bitmap))return bitmap;
        if(bitmap!=null)bitmap.recycle();return null;
    }
}
