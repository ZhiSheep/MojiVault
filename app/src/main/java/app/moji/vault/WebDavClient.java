package app.moji.vault;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Only this collection and direct, locally generated vault filenames are ever requested. */
final class WebDavClient {
    private static final MediaType XML = MediaType.get("application/xml; charset=utf-8");
    private static final MediaType BINARY = MediaType.get("application/octet-stream");
    private static final String PROPERTIES = "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>";
    private static final DateTimeFormatter WIRE = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT);
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
    private static final int LIST_LIMIT = 2 * 1024 * 1024;
    private final HttpUrl folder;
    private final boolean nutstoreDefault;
    private final String authorization;
    private final int limit;
    private final Pattern acceptedName;
    private final String extension;
    private final OkHttpClient http;
    private boolean folderPrepared;

    WebDavClient(String url,String user,String password,int limit,String extension) throws IOException {
        this(url,user,password,limit,extension,null);
    }
    WebDavClient(String url,String user,String password,int limit,String extension,OkHttpClient transport) throws IOException {
        if(!extension.equals("mojibak")&&!extension.equals("mojirss"))throw new IOException("不支持的备份类型");
        this.extension=extension;
        this.acceptedName=Pattern.compile("moji-[0-9]{8}T[0-9]{6}Z-[0-9a-f]{32}"+Pattern.quote("."+extension));
        HttpUrl supplied = validateFolder(url);
        this.nutstoreDefault = isNutstoreRoot(supplied);
        this.folder = nutstoreDefault ? supplied.newBuilder().addPathSegment("MojiVault").addPathSegment("").build() : supplied;
        if (user.contains(":") || user.indexOf('\n') >= 0 || user.indexOf('\r') >= 0
                || (user.isEmpty() && !password.isEmpty())) {
            throw new IOException("请检查网盘用户名。");
        }
        this.authorization = user.isEmpty() ? null : Credentials.basic(user, password, StandardCharsets.UTF_8);
        this.limit = limit;
        this.http = (transport==null?new OkHttpClient.Builder():transport.newBuilder()).followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(40, TimeUnit.SECONDS).writeTimeout(40, TimeUnit.SECONDS)
                .callTimeout(600, TimeUnit.SECONDS).build();
    }

    private static HttpUrl validateFolder(String raw) throws IOException {
        try {
            URI uri = new URI(raw.trim());
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null || path.contains("\\")
                    || unsafePath(uri.getPath()) || !path.equals(uri.normalize().getRawPath()) || path.toLowerCase(Locale.ROOT).matches(".*%(2f|5c|00).*")) {
                throw new IOException("请填写完整的 HTTPS WebDAV 目录地址，不要在网址中填写账号、查询参数或密码。");
            }
            HttpUrl parsed = HttpUrl.get(uri.toASCIIString());
            return parsed.encodedPath().endsWith("/") ? parsed : parsed.newBuilder().addPathSegment("").build();
        } catch (IllegalArgumentException | URISyntaxException ex) {
            throw new IOException("WebDAV 目录地址格式有误。");
        }
    }

    private static boolean unsafePath(String path) {
        if (path == null || path.indexOf('\\') >= 0 || path.indexOf('\0') >= 0) return true;
        for (String part : path.split("/")) if (".".equals(part) || "..".equals(part)) return true;
        return false;
    }

    private static boolean isNutstoreRoot(HttpUrl url) {
        return "dav.jianguoyun.com".equals(url.host()) && url.port() == 443 && "/dav/".equals(url.encodedPath());
    }

    /** A root-only Nutstore address uses a dedicated folder; other addresses are unchanged. */
    static String destinationUrl(String raw) throws IOException {
        HttpUrl input=validateFolder(raw);
        return (isNutstoreRoot(input)?input.newBuilder().addPathSegment("MojiVault").addPathSegment("").build():input).toString();
    }

    /** Stored credentials may only be reused when the user keeps the same HTTPS origin. */
    static boolean sameOrigin(String left,String right) {
        try {
            HttpUrl a=validateFolder(left),b=validateFolder(right);
            return a.scheme().equals(b.scheme())&&a.host().equals(b.host())&&a.port()==b.port();
        } catch(IOException ex) {return false;}
    }


    private Request.Builder request(HttpUrl destination) {
        Request.Builder request = new Request.Builder().url(destination).header("Cache-Control", "no-store");
        if (authorization != null) request.header("Authorization", authorization);
        return request;
    }

    /** Creates only the selected collection, and only after the server reports it missing. */
    void prepareFolder() throws IOException {
        if(folderPrepared)return;
        int found=folderStatus();
        if(found==207){folderPrepared=true;return;}
        if(found!=404||"/".equals(folder.encodedPath()))throw status(found);
        Request create=request(folder).method("MKCOL",null).build();
        int code;
        try(Response response=http.newCall(create).execute()){code=response.code();}
        if(code!=200&&code!=201&&code!=204&&code!=405)throw status(code);
        int after=folderStatus();
        if(after!=207){
            if(code==405&&after==404)throw new IOException("网盘不允许自动创建目录，请先在网盘中创建该目录（HTTP 405）。");
            throw status(after);
        }
        folderPrepared=true;
    }

    private int folderStatus() throws IOException {
        Request probe=request(folder).header("Depth","0").method("PROPFIND",RequestBody.create(PROPERTIES,XML)).build();
        try(Response response=http.newCall(probe).execute()){return response.code();}
    }

    List<String> list() throws IOException {
        if(nutstoreDefault)prepareFolder();
        Request req = request(folder).header("Depth", "1")
                .method("PROPFIND", RequestBody.create(PROPERTIES, XML)).build();
        try (Response response = http.newCall(req).execute()) {
            if (response.code() != 207) throw status(response.code());
            return names(readResponse(response, LIST_LIMIT));
        }
    }

    String uploadFile(File file) throws IOException {
        if(file.length()<1||file.length()>limit)throw new IOException("加密备份大小超出范围。");
        RequestBody body=RequestBody.create(file,BINARY);
        String time = WIRE.format(LocalDateTime.now(ZoneOffset.UTC));
        String name = "moji-" + time + "-" + UUID.randomUUID().toString().replace("-", "") + "."+extension;
        Request req = request(file(name)).header("If-None-Match", "*")
                .put(body).build();
        int result=upload(req);
        // Only retry an explicit missing-directory response, never an uncertain network failure.
        if((result==404||result==409)&&!folderPrepared){prepareFolder();result=upload(req);}
        if(result!=200&&result!=201&&result!=204)throw status(result);
        return name;
    }

    private int upload(Request request) throws IOException {
        try(Response response=http.newCall(request).execute()){return response.code();}
    }

    void downloadFile(String name,File target) throws IOException {
        try(Response r=http.newCall(request(file(name)).get().build()).execute()){
            if(r.code()!=200)throw status(r.code());
            ResponseBody body=r.body();
            if(body==null||body.contentLength()>limit)throw new IOException("网盘文件大小无效。");
            try(FileOutputStream out=new FileOutputStream(target)){VpsClientKt.copyBounded(body.byteStream(),out,limit);}
        }
    }
    private HttpUrl file(String name) throws IOException {
        if (name == null || !acceptedName.matcher(name).matches()) throw new IOException("备份文件名不受支持。");
        return folder.newBuilder().addPathSegment(name).build();
    }

    static String displayTime(String name) {
        try {
            Instant timestamp = LocalDateTime.parse(name.substring(5, 21), WIRE).toInstant(ZoneOffset.UTC);
            return DISPLAY.format(timestamp.atZone(ZoneId.systemDefault()));
        } catch (DateTimeParseException | IndexOutOfBoundsException malformed) { return name; }
    }

    private List<String> names(byte[] bytes) throws IOException {
        String xml = new String(bytes, StandardCharsets.UTF_8);
        if (xml.startsWith("\uFEFF")) xml = xml.substring(1);
        if (xml.indexOf('\0') >= 0 || xml.contains("<!DOCTYPE") || xml.contains("<!ENTITY"))
            throw new IOException("服务器返回了不支持的 XML。");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> { throw new SAXException("external entity"); });
            Document doc = builder.parse(new InputSource(new StringReader(xml)));
            Element root = doc.getDocumentElement();
            if (!dav(root, "multistatus")) throw new IOException("所填地址没有返回 WebDAV 目录。");
            Set<String> results = new LinkedHashSet<>();
            for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!dav(n, "response")) continue;
                Element response = (Element)n;
                if (response.getElementsByTagNameNS("DAV:", "collection").getLength() != 0) continue;
                for (Node child = n.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (!dav(child, "href")) continue;
                    String name = directName(child.getTextContent().trim());
                    if (name != null) results.add(name);
                    break;
                }
            }
            List<String> list = new ArrayList<>(results);
            Collections.sort(list, Collections.reverseOrder());
            return list;
        } catch (IOException ex) { throw ex; }
        catch (Exception invalidXml) { throw new IOException("服务器没有返回有效的 WebDAV 目录。", invalidXml); }
    }

    private static boolean dav(Node node, String tag) {
        return node.getNodeType() == Node.ELEMENT_NODE && "DAV:".equals(node.getNamespaceURI()) && tag.equals(node.getLocalName());
    }

    private String directName(String href) {
        try {
            URI supplied = new URI(href);
            if (unsafePath(supplied.getPath()) || supplied.getRawUserInfo() != null || href.startsWith("//")) return null;
            HttpUrl resolved = folder.resolve(href);
            if (resolved == null || resolved.encodedQuery() != null || resolved.encodedFragment() != null
                    || !resolved.encodedUsername().isEmpty() || !resolved.encodedPassword().isEmpty()) return null;
            List<String> segments = resolved.pathSegments();
            String name = segments.get(segments.size() - 1);
            if (!acceptedName.matcher(name).matches()) return null;
            // Rebuild all GET URLs from the trusted endpoint. Never request a server-supplied href directly.
            return file(name).equals(resolved) ? name : null;
        } catch (IOException | IllegalArgumentException | URISyntaxException ignored) { return null; }
    }

    private static byte[] readResponse(Response response, int max) throws IOException {
        ResponseBody body = response.body();
        if (body == null || body.contentLength() > max) throw new IOException("服务器返回的数据过大或为空。");
        return readLimited(body.byteStream(), max);
    }

    static byte[] readLimited(InputStream input, int max) throws IOException {
        if (input == null) throw new IOException("文件无法读取。");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int n;
        while ((n = input.read(buffer)) != -1) {
            if (output.size() + n > max) throw new IOException("文件超出允许的大小。");
            output.write(buffer, 0, n);
        }
        if (output.size() == 0) throw new IOException("文件是空的。");
        return output.toByteArray();
    }

    private static IOException status(int code) {
        String reason;
        switch (code) {
            case 401: reason = "网盘认证失败，请核对账号和应用密码"; break;
            case 403: reason = "网盘拒绝访问，请检查应用授权、目录读写权限或账号限制"; break;
            case 404: reason = "网盘文件或目录不存在，请检查地址并刷新备份列表"; break;
            case 409: reason = "无法创建或访问目录，请先检查上级目录是否存在"; break;
            case 405: case 501: reason = "服务器未开放所需的 WebDAV 操作"; break;
            case 412: reason = "备份名称已存在，请重试"; break;
            case 413: case 507: reason = "网盘可用空间或上传限额不足"; break;
            default: reason = code >= 300 && code < 400 ? "服务器要求跳转，请直接填写目标目录的 HTTPS 地址" : "网盘未完成此次操作";
        }
        return new IOException(reason + "（HTTP " + code + "）。");
    }
}
