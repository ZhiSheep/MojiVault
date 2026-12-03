package android.graphics;

public final class Bitmap {
    public enum Config { ARGB_8888 }
    private final int width,height;private final int[] pixels;
    private Bitmap(int[] pixels,int width,int height){this.pixels=pixels;this.width=width;this.height=height;}
    public int getWidth(){return width;}
    public int getHeight(){return height;}
    public int getPixel(int x,int y){return pixels[y*width+x];}
    public void recycle(){}
    public static Bitmap createBitmap(int[] pixels,int width,int height,Config config){return new Bitmap(pixels.clone(),width,height);}
    public static Bitmap createScaledBitmap(Bitmap input,int width,int height,boolean filter){
        int[] pixels=new int[width*height];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)pixels[y*width+x]=input.getPixel(x*input.width/width,y*input.height/height);
        return new Bitmap(pixels,width,height);
    }
}
