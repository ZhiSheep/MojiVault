package app.moji.vault;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import okhttp3.Credentials;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/** Uses an in-process transport; no real account, remote writes, or credentials are involved. */
public final class WebDavClientTest {
    private static void check(boolean condition,String why){if(!condition)throw new AssertionError(why);}
    private static final class Dav implements Interceptor {
        final Set<String> dirs=new HashSet<>();
        final Map<String,byte[]> files=new HashMap<>();
        final List<String> calls=new ArrayList<>();
        int denied,createDenied;boolean race,timeoutOnPut;
        Dav(){dirs.add("/dav/");}
        @Override public Response intercept(Chain chain) throws IOException {
            Request req=chain.request();String path=req.url().encodedPath(),method=req.method();
            calls.add(method+" "+path);
            if(!Credentials.basic("fixture","secret",StandardCharsets.UTF_8).equals(req.header("Authorization")))return reply(req,401,"");
            if(denied!=0)return reply(req,denied,"");
            if(method.equals("PROPFIND")){
                if(!dirs.contains(path))return reply(req,404,"");
                StringBuilder xml=new StringBuilder("<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>")
                    .append(path).append("</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>");
                if("1".equals(req.header("Depth")))for(String file:files.keySet())if(file.startsWith(path)&&file.indexOf('/',path.length())<0)
                    xml.append("<d:response><d:href>").append(file).append("</d:href></d:response>");
                return reply(req,207,xml.append("</d:multistatus>").toString());
            }
            if(method.equals("MKCOL")){
                if(createDenied!=0)return reply(req,createDenied,"");
                if(dirs.contains(path))return reply(req,405,"");
                int slash=path.lastIndexOf('/',path.length()-2);
                String parent=slash<0?"/":path.substring(0,slash+1);
                if(!dirs.contains(parent))return reply(req,409,"");
                dirs.add(path);return reply(req,race?405:201,"");
            }
            int slash=path.lastIndexOf('/');String parent=path.substring(0,slash+1);
            if(method.equals("PUT")){
                if(timeoutOnPut)throw new java.net.SocketTimeoutException("fixture timeout");
                if(!dirs.contains(parent))return reply(req,404,"");
                if(!"*".equals(req.header("If-None-Match"))||files.containsKey(path))return reply(req,412,"");
                Buffer bytes=new Buffer();req.body().writeTo(bytes);files.put(path,bytes.readByteArray());return reply(req,201,"");
            }
            if(method.equals("GET")&&files.containsKey(path))return reply(req,200,files.get(path));
            return reply(req,404,"");
        }
        private Response reply(Request req,int status,String body){return reply(req,status,body.getBytes(StandardCharsets.UTF_8));}
        private Response reply(Request req,int status,byte[] body){return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
            .code(status).message("fixture").body(ResponseBody.create(body,MediaType.get("application/xml"))).build();}
    }
    private static WebDavClient client(String url,String password,Dav dav) throws IOException {
        return new WebDavClient(url,"fixture",password,1024,"mojibak",new OkHttpClient.Builder().addInterceptor(dav).build());
    }
    private static void fails(WebDavClient client,String contains) throws Exception {
        try{client.prepareFolder();throw new AssertionError("expected failure");}catch(IOException expected){check(expected.getMessage().contains(contains),"wrong error: "+expected.getMessage());}
    }
    public static void main(String[] args) throws Exception {
        String root="https://dav.jianguoyun.com/dav/",destination=root+"MojiVault/";
        check(WebDavClient.destinationUrl(root).equals(destination),"Nutstore root should use the dedicated folder");
        check(WebDavClient.destinationUrl(root+"Existing").equals(root+"Existing/"),"an explicitly selected folder must remain unchanged");
        check(WebDavClient.sameOrigin(root,destination),"same-origin path changes should retain credentials");
        check(!WebDavClient.sameOrigin(root,"https://example.test/dav/"),"credentials must not carry to another host");
        check(!WebDavClient.sameOrigin(root,"https://dav.jianguoyun.com:8443/dav/"),"credentials must not carry to another port");
        check(!WebDavClient.sameOrigin(root,"http://dav.jianguoyun.com/dav/"),"credentials must not carry to non-HTTPS URLs");
        Dav dav=new Dav();WebDavClient c=client(root,"secret",dav);
        check(c.list().isEmpty(),"new folder should list as empty");
        check(dav.dirs.contains("/dav/MojiVault/"),"missing folder should be created");
        check(dav.calls.contains("MKCOL /dav/MojiVault/"),"creation should target the dedicated folder");
        File input=File.createTempFile("moji-dav-input-",".tmp"),output=File.createTempFile("moji-dav-output-",".tmp");
        try{
            byte[] data="encrypted backup fixture".getBytes(StandardCharsets.UTF_8);Files.write(input.toPath(),data);
            String name=c.uploadFile(input);check(c.list().contains(name),"uploaded version must appear in its directory");
            c.downloadFile(name,output);check(java.util.Arrays.equals(data,Files.readAllBytes(output.toPath())),"uploaded bytes must round trip");
            check(dav.files.containsKey("/dav/MojiVault/"+name),"backup must not be written to Nutstore root");
            Dav uploadFirst=new Dav();String first=client(root,"secret",uploadFirst).uploadFile(input);
            check(uploadFirst.files.containsKey("/dav/MojiVault/"+first),"first upload should create its missing folder and retry");
            Dav already=new Dav();already.dirs.add("/dav/Existing/");client(root+"Existing/","secret",already).uploadFile(input);
            check(already.calls.size()==1&&already.calls.get(0).startsWith("PUT "),"an existing generic folder should not require an extra probe");
            Dav timeout=new Dav();timeout.timeoutOnPut=true;
            try{client(root,"secret",timeout).uploadFile(input);throw new AssertionError("expected timeout");}
            catch(java.net.SocketTimeoutException expected){check(timeout.calls.size()==1,"an uncertain upload must not be retried");}
        }finally{input.delete();output.delete();}
        Dav bad=new Dav();fails(client(destination,"wrong",bad),"HTTP 401");
        check(bad.calls.stream().noneMatch(s->s.startsWith("MKCOL")),"authentication failure must not create a folder");
        Dav forbidden=new Dav();forbidden.denied=403;fails(client(destination,"secret",forbidden),"HTTP 403");
        check(forbidden.calls.stream().noneMatch(s->s.startsWith("MKCOL")),"permission failure must not be treated as a missing folder");
        Dav cannotCreate=new Dav();cannotCreate.createDenied=403;fails(client(destination,"secret",cannotCreate),"HTTP 403");
        check(!cannotCreate.dirs.contains("/dav/MojiVault/"),"a rejected folder creation must not report success");
        Dav unsupported=new Dav();unsupported.createDenied=405;fails(client(destination,"secret",unsupported),"HTTP 405");
        Dav missingParent=new Dav();fails(client(root+"missing/child/","secret",missingParent),"HTTP 409");
        check(!missingParent.dirs.contains("/dav/missing/"),"do not create unrelated parent paths");
        Dav race=new Dav();race.race=true;client(destination,"secret",race).prepareFolder();
        check(race.dirs.contains("/dav/MojiVault/"),"an existing folder race must be rechecked");
        System.out.println("PASS: WebDAV folder creation, authentication boundaries and backup round trip");
    }
}
