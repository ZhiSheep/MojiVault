package app.moji.vault;

public final class SelectiveMatcherTest {
    private static void expect(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        expect(SelectiveMatcher.matches("name","Alice","ALICE","","hello"),"name ignores case");
        expect(SelectiveMatcher.matches("name","Alice","Family","Alice","hello"),"messaging sender");
        expect(!SelectiveMatcher.matches("name","Alice","Alice Smith","","hello"),"name must be exact");
        expect(!SelectiveMatcher.matches("name","Alice","Family","","Alice says hello"),"name must not match body");
        expect(SelectiveMatcher.matches("keyword","MEETING","Family","","Meeting at 2"),"keyword matches content");
        expect(SelectiveMatcher.matches("keyword","ｈｅｌｌｏ","","","hello"),"Unicode normalized");
        expect(!SelectiveMatcher.matches("keyword","\u3000","person","","content"),"Unicode whitespace must not match everything");
        expect(!SelectiveMatcher.matches("keyword",".*","person","","content"),"keywords are literal");
        expect(SelectiveMatcher.matches("keyword",".*","person","","Use .* literally"),"literal punctuation");
        expect(!SelectiveMatcher.matches("other","anything","anything","anything","anything"),"unknown kinds fail closed");
        expect(!SelectiveMatcher.matches("name",null,null,null,null),"missing text fails closed");
        System.out.println("Selective matcher checks passed");
    }
}
