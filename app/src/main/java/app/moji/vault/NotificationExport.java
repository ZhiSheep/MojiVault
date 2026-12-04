package app.moji.vault;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.ZoneId;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Streams a portable, unencrypted JSON Lines export; never uploads the data. */
final class NotificationExport {
    private NotificationExport() {}

    private static void checkCancelled() throws InterruptedIOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("导出已取消");
    }

    private static void line(BufferedWriter out,JSONObject value) throws IOException {
        checkCancelled();out.write(value.toString());out.newLine();
    }

    private static JSONObject time(JSONObject object,String name,long millis) throws JSONException {
        return object.put(name,millis).put(name+"_utc",Instant.ofEpochMilli(millis).toString());
    }

    /**
     * Writes to an already-open user-selected destination. The caller owns and closes the stream.
     * The final complete record is present only after all rows have been written successfully.
     * On API 35+ a read-only WAL snapshot keeps notification writes available during export.
     */
    static void write(Context context,OutputStream destination) throws IOException {
        NotificationStore store=NotificationStore.get(context);
        try { store.prune(); }
        catch(RuntimeException e) {throw new IOException("无法准备通知数据",e);}
        SQLiteDatabase db;
        try { db=store.getReadableDatabase(); }
        catch(RuntimeException e) {throw new IOException("无法打开通知数据",e);}
        BufferedWriter out=new BufferedWriter(new OutputStreamWriter(destination,StandardCharsets.UTF_8),64*1024);
        boolean started=false;
        long records=0,versions=0,buckets=0;
        try {
            checkCancelled();
            long exportedAt=System.currentTimeMillis();
            int retentionDays=NotificationStore.retentionDays(context);
            if(Build.VERSION.SDK_INT>=35)db.beginTransactionReadOnly();
            else db.beginTransactionNonExclusive();
            started=true;
            JSONObject header=new JSONObject().put("type","metadata")
                    .put("format","moji-notification-export").put("schema_version",1)
                    .put("timezone",ZoneId.systemDefault().getId())
                    .put("content_retention_days",retentionDays)
                    .put("content_retention_note","0 means unlimited; already deleted or masked content cannot be recovered")
                    .put("statistics_note","Minute buckets count notification posts and updates independently of content records; count-only sources have no content records")
                    .put("ad_status_note","0: not marked as advertising; 1: removal requested; 2: removed by listener")
                    .put("privacy_note","Notification contents in this export are plaintext")
                    .put("settings",NotificationRules.exportConfig(context));
            time(header,"exported_at_ms",exportedAt);line(out,header);

            String query="SELECT r.id,r.pkg,r.at,r.removed,r.ad,v.id,v.at,v.payload "
                    +"FROM records r JOIN versions v ON v.rid=r.id "
                    +(retentionDays==0?"":"WHERE v.at>=? ")+"ORDER BY r.id,v.id";
            String[] args=retentionDays==0?null:new String[]{Long.toString(exportedAt-retentionDays*86_400_000L)};
            try(Cursor c=db.rawQuery(query,args)) {
                long previous=-1;
                while(c.moveToNext()) {
                    checkCancelled();long id=c.getLong(0);String pkg=c.getString(1);
                    if(id!=previous) {
                        JSONObject record=new JSONObject().put("type","notification")
                                .put("id",id).put("app_package",pkg).put("ad_status",c.getInt(4));
                        time(record,"received_at_ms",c.getLong(2));
                        if(!c.isNull(3))time(record,"removed_at_ms",c.getLong(3));
                        line(out,record);records++;previous=id;
                    }
                    if(!c.isNull(5)) {
                        long at=c.getLong(6);
                        String decrypted=store.decryptForExport(id,pkg,at,c.getBlob(7));
                        JSONArray payload=new JSONArray(decrypted);
                        if(payload.length()!=2||payload.isNull(0)||payload.isNull(1))throw new JSONException("通知内容格式无效");
                        JSONObject version=new JSONObject().put("type","notification_version")
                                .put("notification_id",id).put("version_id",c.getLong(5))
                                .put("app_package",pkg).put("title",payload.getString(0)).put("body",payload.getString(1));
                        time(version,"updated_at_ms",at);line(out,version);versions++;
                    }
                }
            }
            try(Cursor c=db.rawQuery("SELECT pkg,moment,added,summaries FROM buckets ORDER BY moment,pkg",null)) {
                while(c.moveToNext()) {
                    JSONObject bucket=new JSONObject().put("type","statistics_minute")
                            .put("app_package",c.getString(0)).put("notification_count",c.getLong(2))
                            .put("summary_count",c.getLong(3));
                    time(bucket,"minute_start_ms",c.getLong(1));line(out,bucket);buckets++;
                }
            }
            JSONObject end=new JSONObject().put("type","complete").put("notification_records",records)
                    .put("notification_versions",versions).put("statistics_buckets",buckets);
            line(out,end);out.flush();db.setTransactionSuccessful();
        } catch(JSONException|GeneralSecurityException e) {
            throw new IOException("通知数据无法读取，导出未完成",e);
        } catch(RuntimeException e) {
            throw new IOException("导出通知数据失败",e);
        } finally {
            if(started)db.endTransaction();
        }
    }
}
