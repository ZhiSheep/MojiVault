package app.moji.vault;

import javax.crypto.KeyGenerator;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

public class LibraryCacheTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void fail(Runnable op){try{op.run();throw new AssertionError();}catch(Exception expected){}}
    static JSONObject row(String id,String rev){return new JSONObject().put("id",id).put("rev",rev).put("kind","note").put("title","private-fixture");}
    static JSONObject reply(String cursor,boolean full,JSONObject... rows){
        return new JSONObject().put("cursor",cursor).put("reset",full).put("items",new JSONArray(List.of(rows))).put("deleted",new JSONArray());
    }
    public static void main(String[] args)throws Exception{
        var dir=Path.of(args[0],"partition-a");
        var key=KeyGenerator.getInstance("AES").generateKey();
        var valid=new AtomicBoolean(true);
        var c=new LibraryCache(dir.toFile(),key,valid::get);
        var idx=LibraryIndex.INSTANCE;
        var a=row("aaa","v1");var b=row("bbb","v2");
        var full=c.update(false,"",reply("aa",true,a,b));
        ok(idx.rows(full).size()==2);
        c.write("body-aaa",new JSONObject(a.toString()).put("content","private-fixture"));
        c.write("body-bbb",b);
        c.write("draft-dd",a);
        var offline=new LibraryCache(dir.toFile(),key,valid::get);
        ok(offline.detail(a).getString("content").equals("private-fixture") && offline.drafts().size()==1);
        var a2=row("aaa","v3");
        var delta=reply("bb",false,a2);delta.getJSONArray("deleted").put("bbb");
        var merged=c.update(false,"aa",delta);
        ok(idx.rows(merged).size()==1 && idx.cursor(merged).equals("bb") && c.detail(a2)==null && c.detail(b)==null);
        ok(idx.pendingState(a,a2).equals("冲突") && idx.pendingState(a,null).equals("冲突"));
        ok(idx.pendingState(a,a).equals("待同步") && idx.pendingState(row("aaa",""),null).equals("待同步"));
        fail(()->c.update(false,"aa",delta));
        fail(()->c.update(false,"bb",reply("bad?",false)));
        ok(idx.cursor(c.read("kb")).equals("bb"));
        c.update(false,"bb",reply("cc",true,b));
        var legacy=c.update(false,"cc",new JSONObject().put("items",new JSONArray().put(a)));
        ok(idx.cursor(legacy).isEmpty() && idx.rows(legacy).size()==1);
        c.changed(false,a,true);ok(idx.rows(c.read("kb")).isEmpty() && c.drafts().size()==1);
        var oldClip=c.update(true,"",reply("ac",true,b).put("initialized",true));
        var change=reply("ad",false,a).put("initialized",true);
        change.getJSONArray("deleted").put("bbb");
        var updated=c.update(true,"ac",change);
        ok(idx.rows(updated).size()==1 && idx.rows(updated).get(0).getString("id").equals("aaa"));
        ok(idx.cursor(c.read("kb")).isEmpty());
        var clip=c.update(true,"ad",reply("ab",true,a).put("meta",new JSONObject().put("text","private-fixture")));
        ok(!clip.toString().contains("private-fixture") && !clip.toString().contains("title"));
        try(var files=Files.list(dir)){
            for(var f:files.toList())ok(!Files.readString(f,java.nio.charset.StandardCharsets.ISO_8859_1).contains("private-fixture"));
        }
        var other=new LibraryCache(Path.of(args[0],"partition-b").toFile(),key,()->true);
        ok(other.read("kb")==null);
        Files.createDirectories(Path.of(args[0],"partition-b"));
        Files.copy(dir.resolve("kb"),Path.of(args[0],"partition-b","kb"));
        fail(()->other.read("kb"));
        valid.set(false);fail(()->c.read("kb"));fail(()->c.write("draft-dd",a));fail(()->c.update(false,"",reply("bb",true)));
        System.out.println("PASS encrypted cache, offline drafts, cursor reset, delta, deletion, conflict, partition and revocation");
    }
}
