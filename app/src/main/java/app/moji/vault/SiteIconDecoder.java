package app.moji.vault;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/** Bounded decoder for common website icons, including ICO files not supported by Android. */
final class SiteIconDecoder {
    private static final int MAX_BYTES=1024*1024,MAX_SIDE=4096,TARGET=128,MAX_ICO_SIDE=512;
    private SiteIconDecoder(){}

    static Bitmap decode(byte[] data){
        if(data==null||data.length==0||data.length>MAX_BYTES)return null;
        try{
            if(data.length>=6&&u16(data,0)==0&&u16(data,2)==1)return ico(data);
            return SiteIconVisibility.usable(image(data,0,data.length));
        }catch(RuntimeException|OutOfMemoryError invalid){return null;}
    }
    private static int u16(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8);}
    private static long u32(byte[] b,int p){return ((long)u16(b,p))|((long)u16(b,p+2)<<16);}
    private static int i32(byte[] b,int p){return (int)u32(b,p);}
    private static boolean inside(int length,long start,long size){return start>=0&&size>=0&&start<=length&&size<=length-start;}

    private static Bitmap image(byte[] data,int offset,int length){
        if(!inside(data.length,offset,length)||length==0)return null;
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,offset,length,bounds);
        int width=bounds.outWidth,height=bounds.outHeight;
        if(width<1||height<1||width>MAX_SIDE||height>MAX_SIDE||(long)width*height>16L*1024*1024)return null;
        int sample=1;while((width+sample-1)/sample>TARGET||(height+sample-1)/sample>TARGET)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
        Bitmap bitmap=BitmapFactory.decodeByteArray(data,offset,length,options);
        if(bitmap==null)return null;
        if(bitmap.getWidth()>TARGET||bitmap.getHeight()>TARGET){
            float ratio=Math.min((float)TARGET/bitmap.getWidth(),(float)TARGET/bitmap.getHeight());
            Bitmap scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*ratio)),Math.max(1,Math.round(bitmap.getHeight()*ratio)),true);
            if(scaled!=bitmap)bitmap.recycle();return scaled;
        }
        return bitmap;
    }
    private static Bitmap ico(byte[] data){
        int count=u16(data,4);if(count<1||count>64||!inside(data.length,6,16L*count))return null;
        // Prefer a useful resolution near 128px. Try alternatives if the preferred image is unsupported.
        int[] order=new int[count];long[] scores=new long[count];int valid=0;
        for(int i=0;i<count;i++){
            int p=6+i*16,w=data[p]&255,h=data[p+1]&255;if(w==0)w=256;if(h==0)h=256;
            long size=u32(data,p+8),offset=u32(data,p+12);
            if(size<1||offset<6L+16L*count||!inside(data.length,offset,size))continue;
            int larger=Math.max(w,h);long score=larger>=TARGET?larger-TARGET:1000L+TARGET-larger;
            int at=valid;while(at>0&&scores[at-1]>score){scores[at]=scores[at-1];order[at]=order[at-1];at--;}
            scores[at]=score;order[at]=i;valid++;
        }
        for(int j=0;j<valid;j++){
            int p=6+16*order[j],offset=(int)u32(data,p+12),size=(int)u32(data,p+8);
            Bitmap bitmap=SiteIconVisibility.usable(image(data,offset,size));
            if(bitmap==null)bitmap=SiteIconVisibility.usable(dib(data,offset,size));
            if(bitmap!=null)return bitmap;
        }
        return null;
    }
    private static Bitmap dib(byte[] data,int offset,int size){
        if(size<40||!inside(data.length,offset,size))return null;
        long header=u32(data,offset);if(header<40||header>size)return null;
        int width=i32(data,offset+4),twiceHeight=i32(data,offset+8),planes=u16(data,offset+12),depth=u16(data,offset+14);
        if(width<1||width>MAX_ICO_SIDE||twiceHeight==0||twiceHeight==Integer.MIN_VALUE||planes!=1||(depth!=24&&depth!=32)||u32(data,offset+16)!=0)return null;
        int absHeight=Math.abs(twiceHeight);if((absHeight&1)!=0)return null;
        int height=absHeight/2;if(height<1||height>MAX_ICO_SIDE)return null;
        long pixelStart=(long)offset+header,rowBytes=((long)width*depth+31)/32*4,maskBytes=((long)width+31)/32*4;
        long pixels=rowBytes*height,mask=maskBytes*height,end=(long)offset+size;
        if(pixelStart>end||pixels>end-pixelStart)return null;
        long maskStart=pixelStart+pixels;boolean hasMask=mask<=end-maskStart;
        if(depth==24&&!hasMask)return null;
        boolean topDown=twiceHeight<0,alphaPresent=false;
        if(depth==32)for(int y=0;y<height&&!alphaPresent;y++)for(int x=0;x<width;x++){
            int pos=(int)(pixelStart+(long)y*rowBytes+x*4L);if((data[pos+3]&255)!=0){alphaPresent=true;break;}
        }
        if(depth==32&&!alphaPresent&&!hasMask)return null;
        int[] pixelsOut=new int[width*height];
        for(int y=0;y<height;y++){
            int sourceY=topDown?y:height-1-y;
            for(int x=0;x<width;x++){
                int pos=(int)(pixelStart+(long)sourceY*rowBytes+(long)x*(depth/8));
                int blue=data[pos]&255,green=data[pos+1]&255,red=data[pos+2]&255;
                boolean masked=hasMask&&((data[(int)(maskStart+(long)sourceY*maskBytes+(x/8))]>>(7-(x%8)))&1)!=0;
                int alpha=masked?0:depth==32&&alphaPresent?(data[pos+3]&255):255;
                pixelsOut[y*width+x]=(alpha<<24)|(red<<16)|(green<<8)|blue;
            }
        }
        Bitmap bitmap=Bitmap.createBitmap(pixelsOut,width,height,Bitmap.Config.ARGB_8888);
        if(width<=TARGET&&height<=TARGET)return bitmap;
        float ratio=Math.min((float)TARGET/width,(float)TARGET/height);
        Bitmap scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(width*ratio)),Math.max(1,Math.round(height*ratio)),true);
        if(scaled!=bitmap)bitmap.recycle();return scaled;
    }
}
