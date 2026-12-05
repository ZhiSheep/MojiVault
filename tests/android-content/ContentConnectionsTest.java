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
import android.content.SharedPreferences;
import java.io.File;

/** Exercises documented provider contracts using isolated responses and a disposable emulator. */
public final class ContentConnectionsTest extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void expect(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    @Override public void onStart(){
        Bundle out=new Bundle();boolean success=false;Context ctx=getTargetContext();String slot="qa-content-contract";
        SharedPreferences cleanupPrefs=ctx.getSharedPreferences("qa-music-cleanup",Context.MODE_PRIVATE);
        File cleanupRoot=new File(ctx.getCacheDir(),"qa-removed-music-test-"+System.nanoTime());
        try {
            ClassLoader cl=ctx.getClassLoader();Class<?> transport=cl.loadClass("app.moji.vault.ContentTransport");
            Class<?> response=cl.loadClass("app.moji.vault.ContentResponse");
            Constructor<?> resp=response.getConstructor(int.class,String.class,String.class);
            final boolean[] failReview={false},annualDaily={true};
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
                    case "/user/notebooks":
                        expect(body.optInt("count")==20&&!body.has("offset"),"notebook page parameters");
                        if(!body.has("lastSort")) {
                            result.put("books",new JSONArray().put(new JSONObject().put("bookId","b1")
                                .put("book",new JSONObject().put("title","书一").put("author","作者"))
                                .put("noteCount",2).put("reviewCount",3).put("bookmarkCount",4)
                                .put("readingProgress",25).put("sort",1234)))
                                .put("totalBookCount",2).put("hasMore",1);
                        } else if(body.optLong("lastSort")==1234) {
                            result.put("books",new JSONArray().put(new JSONObject().put("bookId","b2")
                                .put("book",new JSONObject().put("title","书二")).put("sort",1000))).put("hasMore",0);
                        } else {
                            result.put("books",new JSONArray().put(new JSONObject().put("bookId","b3")
                                .put("book",new JSONObject().put("title","书三")).put("sort",999))).put("hasMore",1);
                        }
                        break;
                    case "/book/bookmarklist":
                        expect("b1".equals(body.getString("bookId")),"highlight bookId");
                        result.put("updated",new JSONArray().put(new JSONObject().put("markText","划线内容").put("chapterUid",7).put("range","10-20").put("createTime",100)))
                            .put("chapters",new JSONArray().put(new JSONObject().put("chapterUid",7).put("title","第一章")));break;
                    case "/review/list/mine":
                        expect("b1".equals(body.getString("bookid")),"review parameter must be bookid");
                        if(failReview[0])return resp.newInstance(503,"",null);
                        if(body.optLong("synckey")==0)result.put("reviews",new JSONArray().put(new JSONObject().put("review",new JSONObject().put("content","想法内容").put("abstract","划线内容").put("chapterUid",7).put("range","10-20"))))
                            .put("hasMore",1).put("synckey",42);
                        else {expect(body.optLong("synckey")==42,"review cursor");result.put("reviews",new JSONArray()).put("hasMore",0);}
                        break;
                    case "/book/getprogress":result.put("book",new JSONObject().put("progress",1).put("recordReadingTime",3661));break;
                    case "/book/info":result.put("intro","一本书的真实简介").put("category","文学");break;
                    case "/readdata/detail":
                        expect("annually".equals(body.getString("mode")),"annual report must use the annual mode");
                        result.put("totalReadTime",3661).put("readDays",5)
                            .put("readStat",new JSONArray().put(new JSONObject().put("stat","读过").put("counts","18本")))
                            .put("readLongest",new JSONArray().put(new JSONObject().put("book",new JSONObject().put("bookId","b1").put("title","书一").put("cover","https://x.qq.com/a"))));
                        if(annualDaily[0])result.put("dailyReadTimes",new JSONObject().put("1767312000",3600).put("1767398400",0));
                        return resp.newInstance(200,new JSONObject().put("data",result).toString(),null);
                    default:throw new AssertionError("unexpected WeRead API: "+api);
                }
                return resp.newInstance(200,result.toString(),null);
            });
            Class<?> reader=cl.loadClass("app.moji.vault.WeReadClient");Object client=reader.getConstructor(transport).newInstance(readerMock);
            Object shelf=reader.getMethod("shelf",String.class).invoke(client,"wrk-test-value");
            expect(((List<?>)shelf.getClass().getMethod("getBooks").invoke(shelf)).size()==2,"books and albums must both appear");
            expect((Boolean)shelf.getClass().getMethod("getArticles").invoke(shelf),"article entry missing");
            Object notebookPage=reader.getMethod("notebooks",String.class,long.class).invoke(client,"wrk-test-value",0L);
            List<?> notebooks=(List<?>)notebookPage.getClass().getMethod("getBooks").invoke(notebookPage);
            expect(notebooks.size()==1&&((Long)notebookPage.getClass().getMethod("getNextCursor").invoke(notebookPage))==1234L,"notebook first page cursor");
            Object notebook=notebooks.get(0);
            expect((Integer)notebook.getClass().getMethod("getHighlights").invoke(notebook)==2&&
                (Integer)notebook.getClass().getMethod("getThoughts").invoke(notebook)==3&&
                (Integer)notebook.getClass().getMethod("getBookmarks").invoke(notebook)==4,"notebook counts must remain distinct");
            Object secondPage=reader.getMethod("notebooks",String.class,long.class).invoke(client,"wrk-test-value",1234L);
            expect(((List<?>)secondPage.getClass().getMethod("getBooks").invoke(secondPage)).size()==1&&
                secondPage.getClass().getMethod("getNextCursor").invoke(secondPage)==null,"notebook final page");
            Object badCursor=reader.getMethod("notebooks",String.class,long.class).invoke(client,"wrk-test-value",999L);
            expect((Boolean)badCursor.getClass().getMethod("getIncomplete").invoke(badCursor)&&
                badCursor.getClass().getMethod("getNextCursor").invoke(badCursor)==null,"stalled notebook cursor must not loop");
            Object details=reader.getMethod("detail",String.class,String.class).invoke(client,"wrk-test-value","b1");
            expect(((Integer)details.getClass().getMethod("getProgress").invoke(details))==1,"progress 1 must mean 1 percent");
            expect(((Long)details.getClass().getMethod("getReadSeconds").invoke(details))==3661L,"reading time must remain in seconds");
            expect("一本书的真实简介".equals(details.getClass().getMethod("getIntro").invoke(details)),"book overview should use the official intro");
            Object annual=reader.getMethod("yearbook",String.class,int.class).invoke(client,"wrk-test-value",2026);
            expect(((Long)annual.getClass().getMethod("getTotalSeconds").invoke(annual))==3661L,"annual total must use seconds and not sum daily data");
            expect(((Map<?,?>)annual.getClass().getMethod("getDays").invoke(annual)).size()==2,"annual daily data and zero values must remain distinguishable");
            expect("18本".equals(((Map<?,?>)annual.getClass().getMethod("getStatistics").invoke(annual)).get("读过")),"annual counts");
            annualDaily[0]=false;Object noDaily=reader.getMethod("yearbook",String.class,int.class).invoke(client,"wrk-test-value",2026);
            expect(noDaily.getClass().getMethod("getDays").invoke(noDaily)==null,"missing daily detail must not become zero reading");
            expect(((List<?>)details.getClass().getMethod("getExcerpts").invoke(details)).size()==2,"highlights and personal thoughts missing");
            List<?> excerpts=(List<?>)details.getClass().getMethod("getExcerpts").invoke(details);
            Method cards=cl.loadClass("app.moji.vault.ReadingPresentationKt").getMethod("readingCards",List.class,String.class);
            List<?> combined=(List<?>)cards.invoke(null,excerpts,"全部");
            expect(combined.size()==1&&((List<?>)combined.get(0).getClass().getMethod("getThoughts").invoke(combined.get(0))).size()==1,
                "thought and its exact highlighted passage should be displayed together");
            expect(((List<?>)cards.invoke(null,excerpts,"划线")).size()==1&&((List<?>)cards.invoke(null,excerpts,"想法")).size()==1,"reading filters");
            Class<?> excerpt=cl.loadClass("app.moji.vault.ReadingExcerpt");
            Object unrelated=excerpt.getConstructor(String.class,String.class,long.class,boolean.class,String.class,String.class,String.class)
                .newInstance("别的想法","",2L,true,"相似原文","other-chapter","10-20");
            java.util.ArrayList<Object> mixed=new java.util.ArrayList<>(excerpts);mixed.add(unrelated);
            expect(((List<?>)cards.invoke(null,mixed,"全部")).size()==2,"different chapters must not be merged");
            failReview[0]=true;Object partial=reader.getMethod("detail",String.class,String.class).invoke(client,"wrk-test-value","b1");
            expect(((List<?>)partial.getClass().getMethod("getExcerpts").invoke(partial)).size()==1&&(Boolean)partial.getClass().getMethod("getIncomplete").invoke(partial),"partial failure should preserve highlights");
            Object thoughts1=excerpt.getConstructor(String.class,String.class,long.class,boolean.class,String.class,String.class,String.class)
                .newInstance("过去的想法","一",1767312000L,true,"","","");
            Object thoughts2=excerpt.getConstructor(String.class,String.class,long.class,boolean.class,String.class,String.class,String.class)
                .newInstance("现在的想法","二",1767398400L,true,"","","");
            Object highlight=excerpt.getConstructor(String.class,String.class,long.class,boolean.class,String.class,String.class,String.class)
                .newInstance("书中原文","二",1767398400L,false,"","","");
            JSONObject analysis=new JSONObject()
                .put("shifts",new JSONArray().put(new JSONObject().put("title","变化").put("before","过去").put("after","现在")
                    .put("evidence_ids",new JSONArray().put("E1").put("E2")))
                    .put(new JSONObject().put("title","无依据").put("before","旧").put("after","新").put("evidence_ids",new JSONArray().put("E3").put("E99"))))
                .put("actions",new JSONArray().put(new JSONObject().put("title","试一次").put("detail","写下一个想法").put("evidence_ids",new JSONArray().put("E3")))
                    .put(new JSONObject().put("title","虚构").put("detail","不应显示").put("evidence_ids",new JSONArray().put("E99"))));
            Object modelMock=Proxy.newProxyInstance(cl,new Class[]{transport},(proxy,method,args)->{
                if(!method.getName().equals("post"))return null;
                expect("https://model.example/v1/chat/completions".equals(args[0]),"AI endpoint");
                expect("Bearer model-test".equals(((Map<?,?>)args[2]).get("Authorization")),"AI credential should only go to the selected model");
                JSONObject body=(JSONObject)args[1];expect("test-model".equals(body.getString("model")),"AI model name");
                JSONObject envelope=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",analysis.toString()))));
                return resp.newInstance(200,envelope.toString(),null);
            });
            Class<?> settingsType=cl.loadClass("app.moji.vault.ReadingModelSettings"),aiType=cl.loadClass("app.moji.vault.ReadingInsightsClient");
            Object settings=settingsType.getConstructor(String.class,String.class,String.class).newInstance("https://model.example/v1","test-model","model-test");
            Object modelClient=aiType.getConstructor(transport).newInstance(modelMock);
            Object book=((List<?>)shelf.getClass().getMethod("getBooks").invoke(shelf)).get(0);
            Object analyzed=aiType.getMethod("generate",settingsType,book.getClass(),List.class,boolean.class)
                .invoke(modelClient,settings,book,java.util.Arrays.asList(thoughts1,thoughts2,highlight),false);
            expect(((List<?>)analyzed.getClass().getMethod("getShifts").invoke(analyzed)).size()==1,"cognition must cite two dated thoughts");
            expect(((List<?>)analyzed.getClass().getMethod("getActions").invoke(analyzed)).size()==1,"actions without real evidence must be rejected");
            boolean insecureModel=false;try{
                Object invalid=settingsType.getConstructor(String.class,String.class,String.class).newInstance("http://model.example/v1","test-model","model-test");
                settingsType.getMethod("endpoint").invoke(invalid);
            }catch(InvocationTargetException expected){insecureModel=true;}
            expect(insecureModel,"model keys must never be sent over cleartext HTTP");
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
                    if(!params.has("cursor"))result.put("tools",new JSONArray().put(new JSONObject().put("name","notes_search"))).put("nextCursor","page-2");
                    else {expect("page-2".equals(params.getString("cursor")),"MCP cursor");result.put("tools",new JSONArray().put(new JSONObject().put("name","get_library"))).put("nextCursor",JSONObject.NULL);}
                } else if(operation.equals("tools/call")){
                    String name=params.getString("name");JSONObject a=params.getJSONObject("arguments");
                    expect(name.equals("notes_search")&&"测试".equals(a.getString("query")),"MCP tool arguments");
                    result.put("structuredContent",new JSONObject().put("items",new JSONArray().put(new JSONObject().put("id","5").put("title","测试笔记"))));
                } else throw new AssertionError("unexpected MCP method");
                JSONObject envelope=new JSONObject().put("jsonrpc","2.0").put("id",body.get("id")).put("result",result);
                return resp.newInstance(200,envelope.toString(),operation.equals("initialize")?"session-test":null);
            });
            Class<?> mcp=cl.loadClass("app.moji.vault.McpHttpClient");Constructor<?> ctor=mcp.getConstructor(String.class,String.class,transport);
            Object mcpClient=ctor.newInstance("https://example.test/mcp","token-test",mcpMock);
            Set<?> tools=(Set<?>)mcp.getMethod("connect").invoke(mcpClient);
            expect(initialized[0]==1&&tools.size()==2,"MCP initialization or tool pagination");
            JSONObject search=(JSONObject)mcp.getMethod("call",String.class,JSONObject.class).invoke(mcpClient,"notes_search",new JSONObject().put("query","测试"));
            expect(search.getJSONObject("structuredContent").getJSONArray("items").length()==1,"structured MCP result");
            boolean rejected=false;try{ctor.newInstance("http://example.test/mcp","",mcpMock);}catch(InvocationTargetException e){rejected=true;}
            expect(rejected,"MCP must reject cleartext URLs");
            File oldWebView=new File(cleanupRoot,"app_webview_netease_auth");
            File otherWebView=new File(cleanupRoot,"app_webview_external_reader");
            expect(oldWebView.mkdirs()&&otherWebView.mkdirs(),"cleanup fixture directories");
            expect(new File(oldWebView,"cookies").createNewFile()&&new File(otherWebView,"keep").createNewFile(),"cleanup fixture files");
            cleanupPrefs.edit().putString("netease","old").putString("music","old").putString("weread","keep").commit();
            Class<?> cleanup=cl.loadClass("app.moji.vault.LegacyMusicCleanup");
            Method clean=cleanup.getDeclaredMethod("clean",SharedPreferences.class,File.class);clean.setAccessible(true);
            clean.invoke(null,cleanupPrefs,oldWebView);clean.invoke(null,cleanupPrefs,oldWebView);
            expect(!cleanupPrefs.contains("netease")&&!cleanupPrefs.contains("music")&&"keep".equals(cleanupPrefs.getString("weread",null)),"only retired credentials should be removed");
            expect(!oldWebView.exists()&&new File(otherWebView,"keep").exists(),"only isolated retired WebView data should be removed");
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
            success=true;out.putString("result","PASS: reading contracts, MCP transport, encrypted credentials and retired account cleanup");
        }catch(Throwable failure){
            java.io.StringWriter trace=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(trace));
            out.putString("result","FAIL: "+trace);
        }
        finally {ctx.getSharedPreferences("content-connections",0).edit().remove(slot).commit();cleanupPrefs.edit().clear().commit();
            new File(cleanupRoot,"app_webview_external_reader/keep").delete();new File(cleanupRoot,"app_webview_external_reader").delete();cleanupRoot.delete();finish(success?0:1,out);}
    }
}
