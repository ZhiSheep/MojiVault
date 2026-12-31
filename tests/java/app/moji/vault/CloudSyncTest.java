package app.moji.vault;

import java.nio.file.*;
import java.util.*;
import okhttp3.*;
import okio.Buffer;
import org.json.*;

public class CloudSyncTest {
    static void ok(boolean check){ if(!check) throw new AssertionError(); }
    static void reject(Class<?> type,Runnable op){
        try { op.run(); throw new AssertionError("unexpected success"); }
        catch(Exception e){ if(!type.isInstance(e))throw new AssertionError(e); }
    }
    static String response,path,method;
    static int status=200;
    static JSONObject body;
    static void contract(boolean clip){
        var mock=new OkHttpClient.Builder().addInterceptor(chain->{
            if(status==-1)throw new java.net.SocketTimeoutException("offline");
            var req=chain.request();
            ok(req.url().toString().equals("https://mock.invalid/home/moji/v1/sync/"+path));
            ok(req.method().equals(method));
            ok("Bearer fixture".equals(req.header("Authorization")));
            ok("no-store".equals(req.header("Cache-Control")));
            if(req.body()!=null){
                var buf=new Buffer();
                req.body().writeTo(buf);
                body=new JSONObject(buf.readUtf8());
            }
            return new Response.Builder().protocol(Protocol.HTTP_1_1).request(req).message("mock")
                .code(status).body(ResponseBody.create(null,response)).build();
        }).build();
        var revoked=new java.util.concurrent.atomic.AtomicInteger();
        var api=new CloudSync(new VpsClient("https://mock.invalid","fixture",mock),clip,()->{
            revoked.incrementAndGet();
            return kotlin.Unit.INSTANCE;
        });
        String root=clip?"clip":"kb", id=CloudSyncKt.cloudId(clip),rev="b".repeat(64);
        ok(id.matches("[a-f0-9]{"+(clip?24:20)+"}"));
        method="GET";path=root;response="{}";
        for(int code:new int[]{403,401,404,302}){
            status=code;
            try{api.list();throw new AssertionError();}catch(Exception ex){ok(ex instanceof VpsHttpError e && e.getStatus()==code);}
        }
        status=-1;
        reject(java.net.SocketTimeoutException.class,()->api.list());
        ok(revoked.get()==2);
        // Device-page grant: retry the same authenticated GET with no code.
        status=200;response="{\"items\":[]}";
        ok(api.list().getJSONArray("items").length()==0);
        path=root+"?since=fe01";
        ok(api.list("fe01").getJSONArray("items").length()==0);
        reject(IllegalArgumentException.class,()->api.list("bad&extra"));
        method="POST";path="authorize";status=200;response="{\"ok\":true}";
        reject(IllegalArgumentException.class,()->api.authorize("bad"));
        api.authorize("a".repeat(32)); ok(body.length()==1 && body.getString("code").length()==32);
        var row=new JSONObject().put("id",id).put("rev",rev).put(clip?"iv":"kind",clip?"A".repeat(16):"note");
        method="GET";path=root;response=new JSONObject().put("items",new JSONArray().put(row)).toString();
        ok(api.list().getJSONArray("items").length()==1);
        path=root+"/"+id;response=new JSONObject().put("item",row).toString();
        ok(api.detail(id).getString("rev").equals(rev));
        reject(IllegalArgumentException.class,()->api.detail("../other"));
        path=root;method="POST";
        var fields=clip?new JSONObject().put("iv","A".repeat(16)).put("ct_b64","A".repeat(24)):new JSONObject().put("kind","note").put("content","测试");
        status=409;
        reject(VpsConflict.class,()->api.save(id,"",fields));
        ok(body.getString("id").equals(id) && body.getString("rev").isEmpty());
        status=200;
        api.save(id,"",fields); ok(body.getString("rev").isEmpty() && body.getString("id").equals(id));
        if(clip)reject(IllegalArgumentException.class,()->api.save(id,rev,new JSONObject().put("text","x")));
        else reject(IllegalArgumentException.class,()->api.save(id,rev,new JSONObject().put("url","file:///bad")));
        api.save(id,rev,new JSONObject().put("pinned",true));ok(body.length()==3 && body.getBoolean("pinned"));
        status=409;response="{}";
        reject(VpsConflict.class,()->api.save(id,rev,fields));ok(body.getString("rev").equals(rev));
        path=root+"/"+id+"/delete";
        reject(VpsConflict.class,()->api.delete(id,rev));ok(body.length()==1 && body.getString("rev").equals(rev));
        status=200;response="{\"ok\":true}";api.delete(id,rev);
    }
    public static void main(String[] args)throws Exception{
        var fixture=new JSONObject(Files.readString(Path.of(args[0])));
        var cipher=ClipCipher.INSTANCE;
        var pass=fixture.getString("password");
        var meta=fixture.getJSONObject("meta");
        reject(java.security.GeneralSecurityException.class,()->cipher.unlock(meta,pass.trim()));
        var wrong=new JSONObject(meta.toString()).put("iterations",1);
        reject(IllegalArgumentException.class,()->cipher.unlock(wrong,pass));
        var key=cipher.unlock(meta,pass);
        ok(Arrays.equals(key,Base64.getDecoder().decode(fixture.getString("key"))));
        var out=new JSONArray();
        for(int i=0;i<3;i++){
            var item=fixture.getJSONArray("items").getJSONObject(i);
            var data=cipher.open(key,item);
            ok(data.getBoolean("unknown") && data.getString("title").equals("网页"));
            var encrypted=cipher.seal(key,data.put("title","来自 Android"));
            ok(!encrypted.has("title") && encrypted.length()==2);
            var locked=cipher.seal(key,data,true);
            ok(cipher.open(key,locked,true).getString("title").equals("来自 Android"));
            out.put(encrypted);
            item.put("iv",encrypted.getString("iv"));
            reject(java.security.GeneralSecurityException.class,()->cipher.open(key,item));
        }
        Files.writeString(Path.of(args[0]+".out"),out.toString());
        contract(false); contract(true);
        System.out.println("WebCrypto → Android JVM and cloud contract OK");
    }
}
