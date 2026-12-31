package app.moji.vault;

public class FeedXmlTest {
    public static void main(String[] args)throws Exception{
        String base="https://example.org/feed";
        var list=FeedXml.parse(base,"<rss><channel><item><title>A</title><pubDate>Sun, 21 Jun 2026 12:30:00 +0800</pubDate><link>/a</link><description><![CDATA[<p>text</p>]]></description></item></channel></rss>");
        if(list.size()!=1 || !list.get(0)[1].equals("https://example.org/a") || !list.get(0)[2].equals("<p>text</p>"))throw new AssertionError();
        long stamp=java.time.Instant.parse("2026-06-21T04:30:00Z").toEpochMilli();
        if(Long.parseLong(list.get(0)[3])!=stamp)throw new AssertionError("RSS date");
        if(FeedXml.timestamp("bad")!=0||FeedXml.timestamp("")!=0)throw new AssertionError("invalid date");
        list=FeedXml.parse(base,"<feed xmlns='http://www.w3.org/2005/Atom'><entry><updated>2026-07-21T00:00:00Z</updated><published>2026-06-21T12:30:00+08:00</published><title>A</title><link href='/a'/><content>text</content></entry><entry><link href='javascript:bad'/></entry></feed>");
        if(list.size()!=1||Long.parseLong(list.get(0)[3])!=stamp||!list.get(0)[2].equals("text"))throw new AssertionError();
        try{FeedXml.parse(base,"<!DOCTYPE feed><feed/>");throw new AssertionError();}catch(java.io.IOException expected){}
        var article="长".repeat(30000);
        if(!FeedXml.parse(base,"<rss><item><link>/long</link><description>"+article+"</description></item></rss>").get(0)[2].equals(article))throw new AssertionError("long article");
        String big="a".repeat(4097);
        if(!FeedXml.parse(base,"<feed><entry><link href='/"+big+"'/></entry></feed>").isEmpty())throw new AssertionError();
        try{FeedXml.url(base+big);throw new AssertionError();}catch(IllegalArgumentException expected){}
        if(FeedXml.parse(base,"<rss>"+"<item><link>/a</link></item>".repeat(1000)+"</rss>").size()!=60)throw new AssertionError("cap");
        try{FeedXml.parse(base,"<feed>"+"<a>".repeat(65)+"</a>".repeat(65)+"</feed>");throw new AssertionError();}catch(org.xml.sax.SAXException expected){}
        System.out.println("RSS, Atom and input filtering: PASS");
    }
}
