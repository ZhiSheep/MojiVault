package app.moji.vault;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.Xml;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.xmlpull.v1.XmlPullParser;

/** Render only a tiny, local SVG subset; no references, styles, entities or external resources. */
final class SafeSvgIcon {
    private static final String NS="http://www.w3.org/2000/svg";
    private static final Set<String> ROOT=new HashSet<>(Arrays.asList("viewBox","width","height"));
    private static final Set<String> RECT=new HashSet<>(Arrays.asList("x","y","width","height","rx","ry","fill"));
    private static final Set<String> TEXT=new HashSet<>(Arrays.asList("x","y","font-family","font-size","font-weight","fill","text-anchor","dominant-baseline"));
    private SafeSvgIcon(){}
    private static final class Shape {String type,text="";float x,y,w,h,r,size=16;int color=Color.BLACK;boolean bold,center,central;}
    private static float number(String value){
        if(value==null||value.length()>32||!value.matches("[-+]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))throw new IllegalArgumentException();
        float n=Float.parseFloat(value);if(!Float.isFinite(n)||Math.abs(n)>8192)throw new IllegalArgumentException();return n;
    }
    private static int color(String value){
        if(value==null)throw new IllegalArgumentException();String s=value.toLowerCase(Locale.ROOT);
        if(s.matches("#[0-9a-f]{3}"))s="#"+s.charAt(1)+s.charAt(1)+s.charAt(2)+s.charAt(2)+s.charAt(3)+s.charAt(3);
        if(!s.matches("#[0-9a-f]{6}")&&!s.equals("black")&&!s.equals("white"))throw new IllegalArgumentException();
        return Color.parseColor(s);
    }
    static Bitmap decode(byte[] bytes){
        if(bytes==null||bytes.length==0||bytes.length>16*1024)return null;
        String source=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
        if(source.indexOf('&')>=0||source.contains("<!")||source.contains("<?"))return null;
        try{
            XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
            if(p.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL))p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            if(p.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL))return null;p.setInput(new ByteArrayInputStream(bytes),"UTF-8");
            float bx=0,by=0,bw=0,bh=0;boolean root=false;int nodes=0;Shape current=null;ArrayList<Shape> shapes=new ArrayList<>();
            for(int event=p.nextToken();event!=XmlPullParser.END_DOCUMENT;event=p.nextToken()){
                if(event==XmlPullParser.DOCDECL||event==XmlPullParser.ENTITY_REF||event==XmlPullParser.PROCESSING_INSTRUCTION)return null;
                if(event==XmlPullParser.START_TAG){
                    if(++nodes>16||p.getDepth()>2||p.getAttributeCount()>16)return null;
                    String ns=p.getNamespace();if(ns!=null&&!ns.isEmpty()&&!NS.equals(ns))return null;
                    String tag=p.getName();Set<String> allowed;
                    if(p.getDepth()==1&&"svg".equals(tag)&&!root){root=true;allowed=ROOT;}
                    else if(root&&p.getDepth()==2&&"rect".equals(tag)){current=new Shape();current.type="rect";allowed=RECT;}
                    else if(root&&p.getDepth()==2&&"text".equals(tag)){current=new Shape();current.type="text";allowed=TEXT;}
                    else return null;
                    for(int i=0;i<p.getAttributeCount();i++){
                        String attr=p.getAttributeName(i),value=p.getAttributeValue(i),ans=p.getAttributeNamespace(i);
                        if(ans!=null&&!ans.isEmpty()||!allowed.contains(attr)||value==null||value.length()>128)return null;
                        if("viewBox".equals(attr)){String[] parts=value.trim().split("[ ,]+",-1);if(parts.length!=4)return null;
                            bx=number(parts[0]);by=number(parts[1]);bw=number(parts[2]);bh=number(parts[3]);}
                        else if(current==null){if(!"width".equals(attr)&&!"height".equals(attr))return null;number(value);}
                        else switch(attr){
                            case "x":current.x=number(value);break;case "y":current.y=number(value);break;
                            case "width":current.w=number(value);break;case "height":current.h=number(value);break;
                            case "rx":case "ry":current.r=number(value);break;case "fill":current.color=color(value);break;
                            case "font-size":current.size=number(value);break;
                            case "font-weight":current.bold="bold".equalsIgnoreCase(value)||number(value)>=600;break;
                            case "text-anchor":if(!value.equals("start")&&!value.equals("middle"))return null;current.center=value.equals("middle");break;
                            case "dominant-baseline":if(!value.equals("central")&&!value.equals("middle"))return null;current.central=true;break;
                            case "font-family":if(!value.matches("[A-Za-z0-9, _-]{1,128}"))return null;break;
                            default:return null;
                        }
                    }
                    if(current!=null&&p.getDepth()==2)shapes.add(current);
                }else if(event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT){
                    String text=p.getText();if(current!=null&&"text".equals(current.type)&&p.getDepth()==2){current.text+=text;if(current.text.length()>32)return null;}
                    else if(text!=null&&!text.trim().isEmpty())return null;
                }else if(event==XmlPullParser.END_TAG&&p.getDepth()==2)current=null;
            }
            if(!root||bw<=0||bh<=0||shapes.isEmpty())return null;
            Bitmap result=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(result);
            float scale=Math.min(128/bw,128/bh);canvas.translate((128-bw*scale)/2,(128-bh*scale)/2);canvas.scale(scale,scale);canvas.translate(-bx,-by);
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            for(Shape shape:shapes){paint.setColor(shape.color);if("rect".equals(shape.type)){
                    if(shape.w<=0||shape.h<=0||shape.r<0)return null;canvas.drawRoundRect(shape.x,shape.y,shape.x+shape.w,shape.y+shape.h,shape.r,shape.r,paint);
                }else{if(shape.size<=0||shape.text.isEmpty())return null;paint.setTypeface(shape.bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(shape.size);
                    paint.setTextAlign(shape.center?Paint.Align.CENTER:Paint.Align.LEFT);float baseline=shape.central?shape.y-(paint.ascent()+paint.descent())/2:shape.y;
                    canvas.drawText(shape.text,shape.x,baseline,paint);}}
            return result;
        }catch(Exception invalid){return null;}
    }
}
