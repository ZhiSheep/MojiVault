package app.moji.vault;

import android.graphics.Bitmap;
import java.util.Arrays;

public final class SiteIconDecoderTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void put16(byte[] b,int p,int n){b[p]=(byte)n;b[p+1]=(byte)(n>>>8);}
    private static void put32(byte[] b,int p,int n){put16(b,p,n);put16(b,p+2,n>>>16);}
    private static byte[] ico(byte[] payload,int width,int height){
        byte[] b=new byte[22+payload.length];put16(b,2,1);put16(b,4,1);b[6]=(byte)width;b[7]=(byte)height;
        put32(b,14,payload.length);put32(b,18,22);System.arraycopy(payload,0,b,22,payload.length);return b;
    }
    private static byte[] dib(int depth,boolean alpha){
        int row=depth==24?8:8;byte[] b=new byte[40+row*2+8];put32(b,0,40);put32(b,4,2);put32(b,8,4);put16(b,12,1);put16(b,14,depth);
        // DIB rows are bottom-up: bottom left blue, bottom right white; top left red, top right green.
        int step=depth/8;int bottom=40,top=40+row;
        pixel(b,bottom,0,0,255,alpha?128:0,depth);pixel(b,bottom+step,255,255,255,alpha?255:0,depth);
        pixel(b,top,255,0,0,alpha?255:0,depth);pixel(b,top+step,0,255,0,alpha?255:0,depth);
        b[40+row*2+4]=(byte)0x80;return b;
    }
    private static void pixel(byte[] b,int p,int red,int green,int blue,int alpha,int depth){
        b[p]=(byte)blue;b[p+1]=(byte)green;b[p+2]=(byte)red;if(depth==32)b[p+3]=(byte)alpha;
    }
    public static void main(String[] args){
        Bitmap a=SiteIconDecoder.decode(ico(dib(24,false),2,2));
        check(a!=null&&a.getWidth()==2&&a.getHeight()==2,"24-bit ICO");
        check(a.getPixel(0,0)==0x00ff0000&&a.getPixel(1,0)==0xff00ff00,"top row and AND mask");
        check(a.getPixel(0,1)==0xff0000ff&&a.getPixel(1,1)==0xffffffff,"bottom row");
        Bitmap b=SiteIconDecoder.decode(ico(dib(32,true),2,2));
        check(b!=null&&b.getPixel(0,1)==0x800000ff&&b.getPixel(0,0)==0x00ff0000,"32-bit alpha and mask");
        Bitmap fallback=SiteIconDecoder.decode(ico(dib(32,false),2,2));
        check(fallback!=null&&fallback.getPixel(0,1)==0xff0000ff&&fallback.getPixel(0,0)==0x00ff0000,"zero alpha uses AND mask");
        byte[] blank=dib(24,false);blank[56]=(byte)0xc0;blank[60]=(byte)0xc0;
        check(SiteIconDecoder.decode(ico(blank,2,2))==null,"fully transparent icon must fall back");
        byte[] colored=dib(24,false),multi=new byte[38+blank.length+colored.length];put16(multi,2,1);put16(multi,4,2);
        multi[6]=2;multi[7]=2;put32(multi,14,blank.length);put32(multi,18,38);
        multi[22]=2;multi[23]=2;put32(multi,30,colored.length);put32(multi,34,38+blank.length);
        System.arraycopy(blank,0,multi,38,blank.length);System.arraycopy(colored,0,multi,38+blank.length,colored.length);
        check(SiteIconDecoder.decode(multi)!=null,"transparent ICO entry should not hide a later visible entry");
        byte[] png={'P','N','G',0,1,0,0,(byte)128};Bitmap c=SiteIconDecoder.decode(ico(png,0,128));
        check(c!=null&&c.getWidth()<=128&&c.getHeight()<=128,"embedded PNG bounded");
        check(SiteIconDecoder.decode(Arrays.copyOf(ico(dib(24,false),2,2),30))==null,"truncated ICO");
        byte[] outside=ico(dib(24,false),2,2);put32(outside,18,Integer.MAX_VALUE);
        check(SiteIconDecoder.decode(outside)==null,"invalid offset");
        check(SiteIconDecoder.decode(new byte[1024*1024+1])==null,"oversized input");
        byte[] enormous={'P','N','G',0,0x20,0,0x20,0};check(SiteIconDecoder.decode(enormous)==null,"oversized dimensions");
        Bitmap empty=Bitmap.createBitmap(new int[]{0x00123456,0x07112233,0,0},2,2,Bitmap.Config.ARGB_8888);
        check(!SiteIconVisibility.visible(empty),"transparent or imperceptible bitmap");
        Bitmap partial=Bitmap.createBitmap(new int[]{0,0,0,0x08000000},2,2,Bitmap.Config.ARGB_8888);
        check(SiteIconVisibility.visible(partial),"a visible pixel anywhere must be preserved");
        System.out.println("SiteIconDecoder ICO, transparency and bounds: PASS");
    }
}
