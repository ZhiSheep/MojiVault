package app.moji.vault;

public final class SharedTextTest {
    private static void equal(Object expected,Object actual){if(expected==null?actual!=null:!expected.equals(actual))throw new AssertionError("expected "+expected+", got "+actual);}
    private static void yes(boolean value){if(!value)throw new AssertionError("expected true");}
    public static void main(String[] args){
        SharedText.Draft web=SharedText.parse("Example", "https://example.org/path?q=1");
        yes(web.web);equal("Example",web.title);equal("https://example.org/path?q=1",web.url);
        SharedText.Draft titled=SharedText.parse("", "A page\r\nhttps://example.org");
        yes(titled.web);equal("A page",titled.title);equal("https://example.org/",titled.url);
        String prose="A useful explanation with https://example.org and a little more context.";
        SharedText.Draft note=SharedText.parse("",prose);yes(!note.web);equal(prose,note.body);
        SharedText.Draft unsafe=SharedText.parse("", "javascript:alert(1)");yes(!unsafe.web);equal("javascript:alert(1)",unsafe.body);
        String emoji="x".repeat(159)+"😀";
        SharedText.Draft longTitle=SharedText.parse(emoji,"https://example.org");equal(159,longTitle.title.length());
        try{SharedText.parse("", "x".repeat(50_001));throw new AssertionError("too-long content must not be silently truncated");}
        catch(IllegalArgumentException expected){}
        try{SharedText.parse("", " \n ");throw new AssertionError("blank shares must be rejected");}
        catch(IllegalArgumentException expected){}
        System.out.println("Shared text classification: PASS");
    }
}
