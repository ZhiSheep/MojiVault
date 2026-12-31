package app.moji.vault;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import okhttp3.*;
import okio.Buffer;
import org.json.JSONObject;

public class ServerContractTest {
    static int status=200,calls;
    static String response,path="/status",parent;
    static byte[] payload;
    static void ok(boolean b){if(!b)throw new AssertionError("check failed at "+calls);}
    static VpsClient client() {
        var mock=new OkHttpClient.Builder().followRedirects(false).addInterceptor(chain->{
            Request req=chain.request();
            calls++;
            ok(req.url().toString().equals("https://mock.invalid/home/moji/v1"+path));
            ok("Bearer local-fixture".equals(req.header("Authorization")));
            ok("no-store".equals(req.header("Cache-Control")));
            if(path.equals("/status"))ok(req.method().equals("GET"));
            else {
                Buffer buffer=new Buffer();
                req.body().writeTo(buffer);
                ok(Arrays.equals(payload,buffer.readByteArray()));
                ok(parent.equals(req.header("X-Snapshot-Parent")));
            }
            return new Response.Builder().protocol(Protocol.HTTP_1_1).request(req).message("mock")
                .code(status).body(ResponseBody.create(null,response)).build();
        }).build();
        return new VpsClient("https://mock.invalid","local-fixture",mock);
    }

    public static void main(String[] args)throws Exception{
        var api=client();
        response="""
            {"version":1,"sampled_at":1000,"cpu_percent":12.3,"memory_used_bytes":123,"memory_total_bytes":456,
            "disk_used_bytes":10,"disk_total_bytes":40,"uptime_seconds":220,"rx_bps":1024,"tx_bps":200,
            "exit_name":"Salt Lake City","services":{"rss":true,"reminders":false,"backup_timer":true,
            "proxy":true,"cpa":true,"memos":true,"vaultwarden":true},"backup_at":800,"backup_ok":false,
            "snapshot_count":1,"snapshot_bytes":820,"snapshot_limit_bytes":268435456,"snapshot_limit_count":512,
            "snapshot_max_bytes":33554432,"latest_snapshot_at":980,"push_registered":true,"reminder_count":0,
            "kb_count":9,"clip_count":4}
            """;
        var report=api.status();
        ok(report.getCpu()==12.3 && report.get("kb_count")==9 && report.get("clip_count")==4);
        ok(report.get("backup_at")==800 && report.get("latest_snapshot_at")==980);
        ok(report.usage("disk").contains("25.0%") && report.get("reminder_count")==0);
        ok(ServerReport.Companion.bytes(report.get("rx_bps")).equals("1.0 KiB"));
        ok(report.state("backup_ok","ok","failed").equals("failed") && report.state("rss","yes","no").equals("yes"));
        ok(report.freshness(1240).equals("已连接") && report.freshness(1241).contains("过期"));
        ok(new ServerReport(new JSONObject(response).put("stale",true)).freshness(1001).contains("过期"));
        ok(report.freshness(1400).contains("过期") && report.freshness(1001).equals("已连接"));
        response="{\"version\":1,\"cpu_percent\":null,\"rx_bps\":-1,\"exit_name\":null,\"services\":{\"rss\":null}}";
        report=api.status();
        ok(report.getCpu()==null && report.get("rx_bps")==null && report.get("kb_count")==null && report.getExit()==null);
        ok(report.state("rss","yes","no").equals("未知"));
        response="{\"version\":2}";
        try{api.status();throw new AssertionError();}catch(IllegalArgumentException expected){}
        response="{\"error\":\"local-fixture\"}";
        for(int code:new int[]{401,404,507,302}) {
            status=code;
            try{api.status();throw new AssertionError();}catch(Exception e){
                ok(e instanceof VpsHttpError && ((VpsHttpError)e).getStatus()==code && !e.getMessage().contains("local-fixture"));
                if(code==507)ok(e.getMessage().contains("配额"));
            }
        }
        status=507;
        for(var entry:Map.of("snapshot_quota_exceeded","快照配额","storage_full","磁盘","restore_staging_full","暂存","clip_full","剪贴板","kb_full","资料库").entrySet()){
            response=new JSONObject().put("error",entry.getKey()).toString();
            try{api.status();throw new AssertionError();}catch(Exception e){ok(e.getMessage().contains(entry.getValue()) && !ArchiveDelivery.INSTANCE.retryable(e));}
        }
        ok(ArchiveDelivery.INSTANCE.retryable(new java.net.SocketTimeoutException()));
        ok(!ArchiveDelivery.INSTANCE.retryable(new VpsConflict(null)));
        for(String url:List.of("http://mock.invalid","https://mock.invalid/home","https://me@mock.invalid","https://mock.invalid?q=secret")){
            try{VpsClient.Companion.origin(url);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        var file=File.createTempFile("snapshot-",".mojibak");
        try {
            payload="fixture encrypted bytes".getBytes();
            Files.write(file.toPath(),payload);
            var seen=new ArrayList<Integer>();
            var results=ArchiveDelivery.INSTANCE.deliver(file,3,(dest,f)->{
                ok(f==file);
                seen.add(dest);
                if(dest==1)throw new IllegalStateException();
                return kotlin.Unit.INSTANCE;
            });
            ok(seen.equals(List.of(1,2)) && results.get(2).equals("成功") && !results.get(1).equals("成功"));
            path="/snapshots";
            status=409;
            for(String head:List.of("none","a".repeat(64))){
                parent=head;
                int count=calls;
                try{api.upload(file,parent);throw new AssertionError();}catch(Exception e){ok(e instanceof VpsConflict);}
                ok(calls==count+1 && Arrays.equals(Files.readAllBytes(file.toPath()),payload));
            }
            status=201;parent="b".repeat(64);
            String hash=VpsClient.Companion.fileHash(file);
            response=new JSONObject().put("id",hash).toString();
            ok(api.upload(file,parent).equals(hash));
        } finally { file.delete(); }
        System.out.println("PASS status, nulls, age, errors, origin, shared file, independent failures, repeated 409 and confirmed append");
    }
}
