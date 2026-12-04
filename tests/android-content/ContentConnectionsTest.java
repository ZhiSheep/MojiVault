package test.moji.content;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Exercises documented provider contracts using isolated responses and a disposable emulator. */
public final class ContentConnectionsTest extends Instrumentation {
    private boolean live;
    @Override public void onCreate(Bundle args){super.onCreate(args);live="1".equals(args.getString("live"));start();}
    private static void expect(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static JSONObject unpackEapi(String path,String encrypted) throws Exception {
        expect((encrypted.length()&1)==0,"invalid EAPI encoding");byte[] bytes=new byte[encrypted.length()/2];
        for(int i=0;i<bytes.length;i++)bytes[i]=(byte)Integer.parseInt(encrypted.substring(i*2,i*2+2),16);
        Cipher cipher=Cipher.getInstance("AES/ECB/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec("e82ckenh8dichen8".getBytes(StandardCharsets.UTF_8),"AES"));
        String[] parts=new String(cipher.doFinal(bytes),StandardCharsets.UTF_8).split("-36cd479b6b5-",-1);
        expect(parts.length==3&&parts[0].equals("/api/"+path),"wrong EAPI path");
        byte[] hash=MessageDigest.getInstance("MD5").digest(("nobody"+parts[0]+"use"+parts[1]+"md5forencrypt").getBytes(StandardCharsets.UTF_8));
        StringBuilder digest=new StringBuilder();for(byte b:hash)digest.append(String.format("%02x",b&255));
        expect(digest.toString().equals(parts[2]),"wrong EAPI integrity digest");return new JSONObject(parts[1]);
    }
    @Override public void onStart(){
        Bundle out=new Bundle();boolean success=false;Context ctx=getTargetContext();String slot="qa-content-contract";
        try {
            ClassLoader cl=ctx.getClassLoader();Class<?> transport=cl.loadClass("app.moji.vault.ContentTransport");
            Class<?> response=cl.loadClass("app.moji.vault.ContentResponse");
            Constructor<?> resp=response.getConstructor(int.class,String.class,String.class);
            final boolean[] failReview={false};
            Object readerMock=Proxy.newProxyInstance(cl,new Class[]{transport},(proxy,method,args)->{
                if(!method.getName().equals("post"))return null;
                String url=(String)args[0];JSONObject body=(JSONObject)args[1];Map<?,?> headers=(Map<?,?>)args[2];
                expect(url.equals("https://i.weread.qq.com/api/agent/gateway"),"unexpected WeRead endpoint");
                expect("Bearer wrk-test-value".equals(headers.get("Authorization")),"wrong WeRead auth");
                expect("1.0.6".equals(body.getString("skill_version")),"missing skill version");
                JSONObject result=new JSONObject();String api=body.getString("api_name");
                switch(api){
                    case "/shelf/sync":
                        result.put("books",new JSONArray().put(new JSONObject().put("bookId","b1").put("title","书一").put("author","作者").put("finishReading",1)))
                            .put("albums",new JSONArray().put(new JSONObject().put("albumInfo",new JSONObject().put("albumId","a1").put("name","有声书"))))
                            .put("mp",new JSONObject().put("id",1));break;
                    case "/book/bookmarklist":
                        expect("b1".equals(body.getString("bookId")),"highlight bookId");
                        result.put("updated",new JSONArray().put(new JSONObject().put("markText","划线内容").put("chapterUid",7).put("createTime",100)))
                            .put("chapters",new JSONArray().put(new JSONObject().put("chapterUid",7).put("title","第一章")));break;
                    case "/review/list/mine":
                        expect("b1".equals(body.getString("bookid")),"review parameter must be bookid");
                        if(failReview[0])return resp.newInstance(503,"",null);
                        if(body.optLong("synckey")==0)result.put("reviews",new JSONArray().put(new JSONObject().put("review",new JSONObject().put("content","想法内容").put("abstract","原文"))))
                            .put("hasMore",1).put("synckey",42);
                        else {expect(body.optLong("synckey")==42,"review cursor");result.put("reviews",new JSONArray()).put("hasMore",0);}
                        break;
                    case "/book/getprogress":result.put("book",new JSONObject().put("progress",1));break;
                    default:throw new AssertionError("unexpected WeRead API: "+api);
                }
                return resp.newInstance(200,result.toString(),null);
            });
            Class<?> reader=cl.loadClass("app.moji.vault.WeReadClient");Object client=reader.getConstructor(transport).newInstance(readerMock);
            Object shelf=reader.getMethod("shelf",String.class).invoke(client,"wrk-test-value");
            expect(((List<?>)shelf.getClass().getMethod("getBooks").invoke(shelf)).size()==2,"books and albums must both appear");
            expect((Boolean)shelf.getClass().getMethod("getArticles").invoke(shelf),"article entry missing");
            Object details=reader.getMethod("detail",String.class,String.class).invoke(client,"wrk-test-value","b1");
            expect(((Integer)details.getClass().getMethod("getProgress").invoke(details))==1,"progress 1 must mean 1 percent");
            expect(((List<?>)details.getClass().getMethod("getExcerpts").invoke(details)).size()==2,"highlights and personal thoughts missing");
            failReview[0]=true;Object partial=reader.getMethod("detail",String.class,String.class).invoke(client,"wrk-test-value","b1");
            expect(((List<?>)partial.getClass().getMethod("getExcerpts").invoke(partial)).size()==1&&(Boolean)partial.getClass().getMethod("getIncomplete").invoke(partial),"partial failure should preserve highlights");
            final int[] initialized={0};
            Object mcpMock=Proxy.newProxyInstance(cl,new Class[]{transport},(proxy,method,args)->{
                if(!method.getName().equals("post"))return null;
                JSONObject body=(JSONObject)args[1];Map<?,?> headers=(Map<?,?>)args[2];String operation=body.getString("method");
                expect("Bearer token-test".equals(headers.get("Authorization")),"MCP auth header");
                if(!operation.equals("initialize"))expect("session-test".equals(headers.get("Mcp-Session-Id")),"MCP session not retained");
                if(operation.equals("notifications/initialized")){initialized[0]++;return resp.newInstance(202,"",null);}
                JSONObject result=new JSONObject();JSONObject params=body.getJSONObject("params");
                if(operation.equals("initialize"))result.put("protocolVersion","2025-11-25").put("capabilities",new JSONObject());
                else if(operation.equals("tools/list")){
                    if(!params.has("cursor"))result.put("tools",new JSONArray().put(new JSONObject().put("name","music_search"))).put("nextCursor","page-2");
                    else {expect("page-2".equals(params.getString("cursor")),"MCP cursor");result.put("tools",new JSONArray().put(new JSONObject().put("name","get_user_library"))).put("nextCursor",JSONObject.NULL);}
                } else if(operation.equals("tools/call")){
                    String name=params.getString("name");JSONObject a=params.getJSONObject("arguments");
                    if(name.equals("music_search"))expect("song".equals(a.getString("category")),"music search category");
                    else expect(name.equals("get_user_library")&&"playlists".equals(a.getString("section")),"library arguments");
                    result.put("structuredContent",new JSONObject().put("items",new JSONArray().put(new JSONObject().put("id","5").put("title","测试歌曲")
                        .put("canonical_url","https://music.163.com/#/song?id=5").put("artists",new JSONArray().put(new JSONObject().put("name","歌手"))))));
                } else throw new AssertionError("unexpected MCP method");
                JSONObject envelope=new JSONObject().put("jsonrpc","2.0").put("id",body.get("id")).put("result",result);
                return resp.newInstance(200,envelope.toString(),operation.equals("initialize")?"session-test":null);
            });
            Class<?> mcp=cl.loadClass("app.moji.vault.McpMusicClient");Constructor<?> ctor=mcp.getConstructor(String.class,String.class,transport);
            Object music=ctor.newInstance("https://example.test/mcp","token-test",mcpMock);
            Set<?> tools=(Set<?>)mcp.getMethod("connect").invoke(music);
            expect(initialized[0]==1&&tools.size()==2,"MCP initialization or tool pagination");
            Object search=mcp.getMethod("search",String.class,int.class).invoke(music,"测试",1);
            Object library=mcp.getMethod("library",int.class).invoke(music,1);
            expect(((List<?>)search.getClass().getMethod("getEntries").invoke(search)).size()==1,"structured music search");
            expect(((List<?>)library.getClass().getMethod("getEntries").invoke(library)).size()==1,"structured music library");
            boolean rejected=false;try{ctor.newInstance("http://example.test/mcp","",mcpMock);}catch(InvocationTargetException e){rejected=true;}
            expect(rejected,"MCP must reject cleartext URLs");
            Class<?> cookies=cl.loadClass("app.moji.vault.NeteaseCookies");Object cookieObject=cookies.getField("INSTANCE").get(null);
            Method filter=cookies.getMethod("filter",String.class);
            String clean=(String)filter.invoke(cookieObject,"MUSIC_U=mock-session; unrelated=discard; __csrf=mock-csrf");
            expect(clean.equals("MUSIC_U=mock-session; __csrf=mock-csrf"),"music cookie filtering");
            expect(((String)filter.invoke(cookieObject,"__csrf=only")).isEmpty(),"session must be present");
            expect(((String)filter.invoke(cookieObject,"MUSIC_U=x\r\nX-Injected: y")).isEmpty(),"invalid cookie must be rejected");
            Class<?> directTransport=cl.loadClass("app.moji.vault.NeteaseTransport");
            Object directMock=Proxy.newProxyInstance(cl,new Class[]{directTransport},(proxy,method,args)->{
                if(!method.getName().equals("post"))return null;
                String path=(String)args[0];JSONObject request=unpackEapi(path,(String)args[1]);String session=(String)args[2];
                if(path.equals("nuser/account/get")){
                    expect(clean.equals(session),"account request cookie");
                    return new JSONObject().put("code",200).put("profile",new JSONObject().put("userId",123).put("nickname","听众"));
                }
                if(path.equals("cloudsearch/pc")){
                    expect("音乐".equals(request.getString("s"))&&request.getInt("type")==1&&request.getInt("offset")==30,"search pagination");
                    JSONObject song=new JSONObject().put("id",456).put("name","歌名").put("ar",new JSONArray().put(new JSONObject().put("name","歌手")))
                        .put("al",new JSONObject().put("picUrl","https://p1.music.126.net/cover.jpg"));
                    return new JSONObject().put("code",200).put("result",new JSONObject().put("songCount",100).put("songs",new JSONArray().put(song)));
                }
                if(path.equals("user/playlist")){
                    expect(clean.equals(session)&&request.getLong("uid")==123&&request.getInt("offset")==0,"library account and pagination");
                    return new JSONObject().put("code",200).put("more",false).put("playlist",new JSONArray().put(new JSONObject().put("id",789).put("name","我的歌单").put("trackCount",6)));
                }
                throw new AssertionError("unexpected direct music path: "+path);
            });
            Class<?> direct=cl.loadClass("app.moji.vault.NeteaseDirect");Object adapter=direct.getConstructor(String.class,directTransport).newInstance(clean,directMock);
            Object account=direct.getMethod("account").invoke(adapter);expect((Long)account.getClass().getMethod("getId").invoke(account)==123L,"account id");
            Object directSearch=direct.getMethod("search",String.class,int.class).invoke(adapter,"音乐",2);
            List<?> songs=(List<?>)directSearch.getClass().getMethod("getEntries").invoke(directSearch);expect(songs.size()==1&&(Boolean)directSearch.getClass().getMethod("getHasMore").invoke(directSearch),"direct search result and next page");
            Object song=songs.get(0);expect("歌手".equals(song.getClass().getMethod("getSubtitle").invoke(song)),"direct song artist");
            expect("https://music.163.com/#/song?id=456".equals(song.getClass().getMethod("getUrl").invoke(song)),"official song link");
            Object directLibrary=direct.getMethod("library",long.class,int.class).invoke(adapter,123L,1);
            List<?> playlists=(List<?>)directLibrary.getClass().getMethod("getEntries").invoke(directLibrary);expect(playlists.size()==1&&!(Boolean)directLibrary.getClass().getMethod("getHasMore").invoke(directLibrary),"direct library parsing");
            expect("6 首".equals(playlists.get(0).getClass().getMethod("getSubtitle").invoke(playlists.get(0))),"playlist track count");
            Object expiredTransport=Proxy.newProxyInstance(cl,new Class[]{directTransport},(proxy,method,args)->new JSONObject().put("code",301));
            Object expired=direct.getConstructor(String.class,directTransport).newInstance(clean,expiredTransport);boolean expiredRejected=false;
            try{direct.getMethod("account").invoke(expired);}catch(InvocationTargetException e){expiredRejected=e.getCause().getMessage().contains("登录已失效");}
            expect(expiredRejected,"expired session should give actionable feedback");
            if(live){
                Object real=direct.getConstructor().newInstance();Object realSearch=direct.getMethod("search",String.class,int.class).invoke(real,"周杰伦",1);
                expect(!((List<?>)realSearch.getClass().getMethod("getEntries").invoke(realSearch)).isEmpty(),"live anonymous music search returned no results");
            }
            Class<?> bufferType=cl.loadClass("okio.Buffer"),sourceType=cl.loadClass("okio.BufferedSource"),sse=cl.loadClass("app.moji.vault.ContentSse");
            Object stream=bufferType.getConstructor().newInstance();
            bufferType.getMethod("writeUtf8",String.class).invoke(stream,": ping\n\ndata: {\"jsonrpc\":\"2.0\",\"method\":\"notice\"}\n\ndata: {\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{}}\n\n");
            String event=(String)sse.getMethod("read",sourceType,String.class).invoke(sse.getField("INSTANCE").get(null),stream,"7");
            expect(new JSONObject(event).getInt("id")==7,"SSE should ignore notifications and return the matching response");
            Class<?> activity=cl.loadClass("app.moji.vault.ContentHubActivity");
            Object[] owners=new Object[1];Throwable[] constructionError=new Throwable[1];
            runOnMainSync(()->{try{owners[0]=activity.getDeclaredConstructor().newInstance();}catch(Throwable e){constructionError[0]=e;}});
            if(constructionError[0]!=null)throw constructionError[0];Object owner=owners[0];
            Method display=activity.getDeclaredMethod("message",Throwable.class);display.setAccessible(true);
            String safe=(String)display.invoke(owner,new java.io.IOException("private-host-secret"));
            expect(!safe.contains("private-host-secret"),"system exception details must not reach the UI");
            Class<?> secrets=cl.loadClass("app.moji.vault.ContentSecrets");Object store=secrets.getField("INSTANCE").get(null);
            JSONObject value=new JSONObject().put("key","wrk-private-test-value");secrets.getMethod("write",Context.class,String.class,JSONObject.class).invoke(store,ctx,slot,value);
            String raw=ctx.getSharedPreferences("content-connections",0).getString(slot,"");
            expect(!new String(Base64.decode(raw,Base64.NO_WRAP),java.nio.charset.StandardCharsets.ISO_8859_1).contains("wrk-private-test-value"),"connection secret is plaintext");
            expect("wrk-private-test-value".equals(((JSONObject)secrets.getMethod("read",Context.class,String.class).invoke(store,ctx,slot)).getString("key")),"secret round trip");
            success=true;out.putString("result","PASS: reading contracts, MCP and direct music parsing, authentication and encrypted credentials");
        }catch(Throwable failure){
            java.io.StringWriter trace=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(trace));
            out.putString("result","FAIL: "+trace);
        }
        finally {ctx.getSharedPreferences("content-connections",0).edit().remove(slot).commit();finish(success?0:1,out);}
    }
}
