package app.moji.vault;

import java.util.*;

public final class FeedLogicTest {
    static final FeedLogic logic = FeedLogic.INSTANCE;
    static void expect(boolean value) {
        if (!value) throw new AssertionError();
    }
    public static void main(String[] args) {
        var legacy = logic.legacy("[[\"A\",\"Title\",\"url\",\"text\",true,true],[\"B\",\"Other\",\"url\",\"other\",false,false]]");
        expect(legacy.size()==2 && legacy.get(0).getRead() && legacy.get(0).getSaved());
        expect(!legacy.get(1).getRead() && !legacy.get(1).getSaved());
        boolean rejected=false;
        try { logic.legacy("[[\"incomplete\"]]"); } catch (Exception bad) { rejected=true; }
        expect(rejected);
        var previous = new Story("A","Title","url","history",true,true,1000L);
        var before = List.of(previous,legacy.get(1));
        var update = new Story("A","Edited","url","",false,false,0L);
        Map<String,List<Story>> mixed = new HashMap<>();
        mixed.put("A",List.of(update,update));
        mixed.put("B",null);
        var merged=logic.merge(before,mixed,"");
        expect(merged.size()==2 && merged.get(1).equals(before.get(1)));
        var edited=merged.get(0);
        expect(edited.getPublished()==1000 && edited.getRead() && edited.getSaved());
        expect(edited.getTitle().equals("Edited") && edited.getBody().equals("history"));
        expect(logic.matches(edited,2,"HIST") && !logic.matches(edited,1,""));
        expect(logic.matches(merged.get(1),1,"oth") && !logic.matches(merged.get(1),2,""));
        expect(logic.merge(before,Map.of("A",List.of()),"").equals(before));
        var reading=new Story("A","open","current","",true,false,0);
        List<Story> fresh=new ArrayList<>();
        for(int i=0;i<60;i++)fresh.add(new Story("A","entry","p"+i,"",false,false,0));
        var retained=logic.merge(List.of(previous,reading),Map.of("A",fresh),reading.getKey());
        expect(retained.size()==62 && retained.contains(previous) && retained.contains(reading));
        var longStory = new Story("A","Title","url","x".repeat(9000),true,true,1000L);
        var preview = longStory.preview();
        expect(preview.getBody().length()==180 && preview.getPreviewOnly());
        expect(logic.merge(List.of(preview),Map.of("A",List.of(update)),"").get(0).getPreviewOnly());
        expect(!logic.merge(List.of(preview),Map.of("A",List.of(longStory)),"").get(0).getPreviewOnly());
        var text = "a".repeat(1199)+"📖"+"b".repeat(2500);
        var blocks = logic.blocks(text);
        expect(String.join("",blocks).equals(text) && blocks.get(0).length()==1199);
        logic.checkRevision(2L,2L);
        try { logic.checkRevision(3L,2L); throw new AssertionError(); }
        catch (ConcurrentModificationException expected) {}
        System.out.println("PASS legacy, invalid data, mixed failures, duplicates, flags, filters, retention, revision conflict");
    }
}
