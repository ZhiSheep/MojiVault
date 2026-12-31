package app.moji.vault;

import javax.crypto.KeyGenerator;
import java.nio.file.*;
import okhttp3.*;
import okio.Buffer;
import org.json.*;

public final class FusionFeedTest {
    static int status = 200;
    static String expected;
    static JSONObject response, sent;
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    static JSONObject row(long id, boolean unread, boolean saved) {
        return new JSONObject().put("id",id).put("url","https://example.org/"+id).put("title","article")
                .put("feed","Example").put("published_at",123).put("unread",unread).put("saved",saved);
    }
    public static void main(String[] args) throws Exception {
        var mock = new OkHttpClient.Builder().addInterceptor(chain -> {
            var req = chain.request();
            check(req.url().toString().equals("https://fixture.invalid/home/moji/v1/rss/items"+expected));
            check("Bearer fixture".equals(req.header("Authorization")));
            check("no-store".equals(req.header("Cache-Control")));
            if (status == -1) throw new java.net.SocketTimeoutException();
            if (req.body()!=null) {
                Buffer b = new Buffer();
                req.body().writeTo(b);
                sent = new JSONObject(b.readUtf8());
            }
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status).message("mock")
                .body(ResponseBody.create(response.toString(),MediaType.get("application/json"))).build();
        }).build();
        var folder = Path.of(args[0],"rss");
        var cache = new LibraryCache(folder.toFile(), KeyGenerator.getInstance("AES").generateKey(), () -> true);
        var f = new FusionFeed(new VpsClient("https://fixture.invalid","fixture",mock), cache);
        expected = "?limit=40";
        response = new JSONObject().put("items",new JSONArray().put(row(4,true,false))).put("next_before",4);
        var first = f.refresh(f.cached(),false);
        expected = "?limit=40&before=4";
        response = new JSONObject().put("items",new JSONArray().put(row(3,false,false))).put("next_before",JSONObject.NULL);
        var all = f.refresh(first,true);
        check(all.getItems().size()==2 && all.getNext()==null);
        var item = all.getItems().get(0);
        expected = "/4";
        response = new JSONObject().put("item",row(4,true,false).put("content","offline article"));
        check(f.article(item).equals("offline article"));
        check(!new String(Files.readAllBytes(folder.resolve("rss-4"))).contains("offline article"));
        response = new JSONObject().put("item",row(4,false,false));
        var read = f.toggle(all,item,"unread");
        check(sent.length()==2 && !sent.getBoolean("unread") && sent.getBoolean("expected_unread"));
        response = new JSONObject().put("item",row(4,false,true));
        var saved = f.toggle(read,read.getItems().get(0),"saved");
        check(sent.length()==2 && sent.getBoolean("saved") && !sent.getBoolean("expected_saved"));
        for (int code : new int[]{-1,401,403,404,409,429}) {
            status = code;
            try { f.toggle(saved,saved.getItems().get(0),"saved"); throw new AssertionError(); }
            catch (Exception ex) {
                if(code==409)check(ex instanceof VpsConflict);
                if(code==403)check(FusionFeedKt.readingError(ex).contains("开启阅读"));
                if(code==-1)check(ex instanceof java.net.SocketTimeoutException);
            }
            check(f.cached().equals(saved) && f.cachedText(item).equals("offline article"));
        }
        status = 200;
        expected = "?limit=40";
        response = new JSONObject().put("items",new JSONArray().put(row(4,false,true).put("url","javascript:example")));
        try { f.refresh(saved,false); throw new AssertionError(); }
        catch (IllegalArgumentException expectedError) { check(f.cached().equals(saved)); }
        response = new JSONObject().put("items",new JSONArray().put(row(5,true,false)).put(row(4,true,true)));
        var remote = f.refresh(saved,false);
        check(remote.getItems().size()==3 && remote.getItems().get(1).getUnread());
        try { f.refresh(first,false); throw new AssertionError(); }
        catch (Exception ex) { check(ex instanceof VpsConflict && f.cached().equals(remote)); }
        check(f.cachedText(item).equals("offline article"));
        System.out.println("Fusion pagination, encrypted offline reading, conditional writes and failures PASS");
    }
}
