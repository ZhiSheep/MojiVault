package app.moji.vault;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.io.*;
import okhttp3.*;
import okio.Buffer;
import org.json.*;
import kotlin.Unit;

public final class StudioClientTest {
    static String expected, reply, method;
    static byte[] sent;
    static int status=200;
    static void check(boolean b) {if(!b)throw new AssertionError();}
    static void fails(Class<?> type,Runnable fn){
        try {fn.run();throw new AssertionError("Unexpected success");}
        catch(Exception e){if(!type.isInstance(e))throw new AssertionError(e);}
    }
    public static void main(String[] args)throws Exception{
        var http=new OkHttpClient.Builder().addInterceptor(chain->{
            var req=chain.request();
            check(req.url().toString().equals("https://mock.invalid/home/moji/v1/"+expected));
            check(req.method().equals(method));
            check("Bearer fixture".equals(req.header("Authorization")));
            if(req.body()!=null){
                Buffer buf=new Buffer();
                req.body().writeTo(buf);
                sent=buf.readByteArray();
                if(expected.equals("stt"))check(req.body().contentType().toString().equals("audio/mp4"));
            }
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status).message("mock")
                .body(ResponseBody.create(reply, MediaType.get("text/event-stream"))).build();
        }).build();
        var vps=new VpsClient("https://mock.invalid","fixture",http);
        var api=new StudioClient(vps);
        expected="chat";method="GET";reply="{\"messages\":[{\"role\":\"assistant\",\"content\":\"hello\"}]}";
        check(api.history().get(0).getContent().equals("hello"));
        method="POST";
        reply=": ping\r\n\r\nevent: chunk\r\ndata: {\"content\":\"你\"}\r\n\r\n"+
            "event: chunk\ndata: {\"content\":\"好\"}\n\nevent: done\ndata: {\"text\":\"你好！\"}\n\n";
        var partial=new StringBuilder();
        check(api.chat("测试",x->{partial.append(x);return Unit.INSTANCE;}).equals("你好！"));
        check(partial.toString().equals("你好"));
        var payload=new JSONObject(new String(sent));
        check(payload.length()==1 && payload.getString("text").equals("测试"));
        fails(IllegalArgumentException.class,()->api.chat("x".repeat(16001),x->Unit.INSTANCE));
        reply="event: error\ndata: {\"message\":\"private\"}\n\n";
        fails(IOException.class,()->api.chat("test",x->Unit.INSTANCE));
        reply="event: chunk\ndata: {\"content\":\"partial\"}\n\n";
        fails(IOException.class,()->api.chat("test",x->Unit.INSTANCE));
        expected="chat/cancel";reply="{}";api.stopRemote();
        check(new JSONObject(new String(sent)).length()==0);
        expected="stt";reply="{\"text\":\"明天下午三点\"}";
        File sample=new File(args[0]);
        check(api.transcribe(sample).equals("明天下午三点"));
        check(Arrays.equals(Files.readAllBytes(sample.toPath()),sent));
        try(var oversized=new RandomAccessFile(new File(sample.getParent(),"oversized"),"rw")){
            oversized.setLength(6291457);
            fails(IllegalArgumentException.class,()->api.transcribe(new File(sample.getParent(),"oversized")));
        }
        for(int code:new int[]{401,403,404,409,429}){
            status=code;
            fails(code==409?VpsConflict.class:VpsHttpError.class,()->api.transcribe(sample));
        }
        check(StudioClientKt.studioError(new VpsHttpError(403),"语音").contains("开启语音"));
        check(StudioClientKt.studioError(new VpsHttpError(403),"AI").contains("开启AI"));
        var now=LocalDateTime.of(2026,12,31,16,0);
        check(StudioClientKt.reminderTime("明天下午三点半开会",now).equals(LocalDateTime.of(2027,1,1,15,30)));
        check(StudioClientKt.defaultService("https://other.invalid","vault").isEmpty());
        check(StudioClientKt.defaultService("https://work.sleepyqing.cv","memos").equals("https://memos.sleepyqing.cv"));
        fails(IllegalArgumentException.class,()->StudioClientKt.serviceOrigin("https://a:b@example.org"));
        fails(IllegalArgumentException.class,()->StudioClientKt.serviceOrigin("https://example.org/?token=x"));
        fails(IllegalArgumentException.class,()->StudioClientKt.serviceOrigin("http://example.org"));
        check(StudioClientKt.reminderTime("明天下午3点半开会",now).equals(LocalDateTime.of(2027,1,1,15,30)));
        check(StudioClientKt.reminderTime("2027-02-29 09:30",now)==null);
        check(StudioClientKt.reminderTime("今天 23:45",now).getHour()==23);
        check(StudioClientKt.reminderTime("无时间",now)==null);
        status=200;expected="sync/kb";
        var cloud=new CloudSync(vps,false);
        String id="a".repeat(20);
        reply=new JSONObject().put("item",new JSONObject().put("id",id).put("kind","note").put("rev","b".repeat(64))).toString();
        var data=new JSONObject().put("kind","note").put("title","fixture").put("image_text","ocr")
            .put("image_data","data:image/jpeg;base64,/9j/2Q==");
        cloud.save(id,"",data);
        var json=new JSONObject(new String(sent));
        check(json.getString("image_text").equals("ocr") && json.getString("image_data").equals(data.getString("image_data")));
        fails(IllegalArgumentException.class,()->StudioClientKt.validatePhoto("data:image/svg+xml;base64,AAAA"));
        fails(IllegalArgumentException.class,()->StudioClientKt.validatePhoto("data:image/png;base64,"+"A".repeat(2796204)));
        System.out.println("PASS SSE stream, final, error, truncation, cancellation request, history, audio, permission, reminder and cloud image");
    }
}
