package app.moji.vault;

import java.io.*;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import okhttp3.HttpUrl;

final class FeedXml {
    static long timestamp(String text) {
        if (text.isEmpty() || text.length()>96) return 0;
        try { return java.time.Instant.parse(text).toEpochMilli(); }
        catch (java.time.DateTimeException | ArithmeticException ignored) {}
        try { return java.time.ZonedDateTime.parse(text, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli(); }
        catch (java.time.DateTimeException | ArithmeticException ignored) { return 0; }
    }
    static String url(String value) {
        HttpUrl u=HttpUrl.get(value.trim());
        if(u.toString().length()>4096||!u.isHttps()||!u.username().isEmpty()||!u.password().isEmpty())throw new IllegalArgumentException();
        return u.newBuilder().fragment(null).build().toString();
    }
    static List<String[]> parse(String source,String xml)throws Exception {
        if(xml.length()>2097152 || xml.contains("<!DOCTYPE") || xml.indexOf(0)>=0)throw new IOException();
        HttpUrl base=HttpUrl.get(url(source));
        List<String[]> items=new ArrayList<>();
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XMLReader reader=factory.newSAXParser().getXMLReader();
        reader.setEntityResolver((publicId,systemId)->{throw new SAXException();});
        reader.setContentHandler(new DefaultHandler(){
            int depth,entry;
            boolean feed;
            String title,link,body,field,date;
            StringBuilder text=new StringBuilder();
            public void startElement(String uri,String n,String q,Attributes a)throws SAXException{
                if(++depth>64)throw new SAXException();
                if(depth==1)feed=n.equals("feed")||n.equals("rss")||n.equals("RDF");
                if(entry==0&&(n.equals("item")||n.equals("entry"))){
                    entry=depth;title=link=body=field=date="";
                }else if(entry>0&&depth==entry+1){
                    text.setLength(0);field=n;
                    String href=a.getValue("href"),rel=a.getValue("rel");
                    if(n.equals("link")&&href!=null&&(rel==null||rel.equals("alternate")))link=href;
                }
            }
            public void characters(char[] b,int start,int len){
                if(entry>0&&text.length()<12000)text.append(b,start,Math.min(len,12000-text.length()));
            }
            public void endElement(String uri,String n,String q)throws SAXException{
                if(depth==1&&!feed)throw new SAXException();
                if(entry>0&&depth==entry+1){
                    String val=text.toString().trim();
                    if(field.equals("pubDate")||field.equals("published")||field.equals("date")||(field.equals("updated")&&date.isEmpty()))date=val;
                    if(field.equals("title"))title=val;
                    if(field.equals("link")&&!val.isEmpty())link=val;
                    if(field.equals("description")||field.equals("summary")||field.equals("content")||field.equals("encoded"))
                        if(val.length()>body.length())body=val;
                }
                if(depth==entry){
                    entry=0;
                    HttpUrl u=link.isEmpty()||link.length()>4096?null:base.resolve(link);
                    if(u!=null&&u.toString().length()<=4096&&u.isHttps()&&u.username().isEmpty()&&u.password().isEmpty()&&items.size()<60)
                        items.add(new String[]{title,url(u.toString()),body,Long.toString(timestamp(date))});
                }
                depth--;
            }
        });
        reader.parse(new InputSource(new StringReader(xml)));
        return items;
    }
}
