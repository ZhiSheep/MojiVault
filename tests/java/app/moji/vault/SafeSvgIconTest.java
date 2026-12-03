package app.moji.vault;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.nio.charset.StandardCharsets;

public final class SafeSvgIconTest {
    private static void expect(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Bitmap icon(String xml){return SafeSvgIcon.decode(xml.getBytes(StandardCharsets.UTF_8));}
    private static void reject(String xml,String why){expect(icon(xml)==null,why);}
    private static String wrap(String body){return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\">"+body+"</svg>";}
    public static void main(String[] args){
        String shape="<rect width=\"512\" height=\"512\" rx=\"96\" fill=\"#222222\"/>";
        String text="<text x=\"256\" y=\"256\" font-family=\"Inter, sans-serif\" font-size=\"300\" font-weight=\"800\" fill=\"#fff\" text-anchor=\"middle\" dominant-baseline=\"central\">A</text>";
        Bitmap result=icon(wrap(shape+text));expect(result!=null&&result.getWidth()==128&&result.getHeight()==128,"sample must render at fixed size");
        expect(Canvas.rectangles==1&&Canvas.texts==1,"sample must render both shapes");
        reject("<!DOCTYPE svg [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>"+wrap(shape),"doctype and entity");
        reject(wrap("<text x=\"1\" y=\"2\">&amp;</text>"),"entity reference");
        reject("<?xml version=\"1.0\"?>"+wrap(shape),"processing instruction");
        reject(wrap("<rect width=\"12\" height=\"12\" href=\"https://example.org/x\"/>"),"href");
        reject("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" viewBox=\"0 0 12 12\"><rect width=\"12\" height=\"12\" xlink:href=\"https://example.org/x\"/></svg>","xlink href");
        reject(wrap("<rect width=\"12\" height=\"12\" style=\"fill:red\"/>"),"CSS style");
        reject(wrap("<rect width=\"12\" height=\"12\" fill=\"url(https://example.org/x)\"/>"),"external paint");
        reject(wrap("<image href=\"https://example.org/x\"/>"),"external image");
        reject(wrap("<script>alert(1)</script>"),"script");
        reject(wrap("<rect width=\"12\" height=\"12\" onclick=\"x()\"/>"),"event handler");
        reject(wrap("<g><rect width=\"1\" height=\"1\"/></g>"),"nesting");
        reject(wrap("<rect width=\"1e309\" height=\"1\"/>"),"infinite value");
        reject(wrap("<rect width=\"NaN\" height=\"1\"/>"),"NaN");
        reject(wrap("<rect width=\"8193\" height=\"1\"/>"),"large coordinate");
        reject(wrap("<text x=\"1\" y=\"2\">"+"A".repeat(33)+"</text>"),"long text");
        reject(wrap(shape.repeat(17)),"node count");
        reject(wrap(" ".repeat(17*1024)+shape),"long input");
        reject(wrap("<path d=\"M0 0 L10 10\"/>"),"unapproved tag");
        reject("<svg xmlns=\"https://evil.example/ns\" viewBox=\"0 0 1 1\"><rect width=\"1\" height=\"1\"/></svg>","namespace");
        reject("<svg viewBox=\"0 0 0 1\"><rect width=\"1\" height=\"1\"/></svg>","zero viewport");
        System.out.println("SafeSvgIcon allowlist and hostile inputs: PASS");
    }
}
