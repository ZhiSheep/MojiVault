package app.moji.vault;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.text.Html;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

/** Private, bounded copies of randomly selected Commons photos, with a local fallback. */
final class TimeRandomPhoto {
    private static final String SCHEME="moji-photo",LOCAL="local",BUILTIN="builtin",PREF="time-random-photos";
    private static final int[] OFFLINE_IMAGES={R.drawable.web_earthrise,R.drawable.time_offline_1,R.drawable.time_offline_2,
            R.drawable.time_offline_3,R.drawable.time_offline_4,R.drawable.time_offline_5};
    private static final String[] OFFLINE_CREDITS={"NASA · Earthrise · 已缩放/裁剪","Kreuzschnabel · CC BY-SA 3.0 · 已缩放/裁剪",
            "Ximonic (Simo Räsänen) · CC BY-SA 3.0 · 已缩放/裁剪","George Chernilevsky · Public domain · 已缩放/裁剪",
            "JJ Harrison · CC BY-SA 3.0 · 已缩放/裁剪","Diliff · CC BY-SA 3.0 · 已缩放/裁剪"};
    private static final String[] OFFLINE_LINKS={"https://images.nasa.gov/details/as08-14-2383",
            "https://commons.wikimedia.org/wiki/File:2013_Rainbow_over_Washfold.jpg",
            "https://commons.wikimedia.org/wiki/File:From_Tennfjorden_towards_Raftsundet,_Hinn%C3%B8ya,_Norway,_2015_September_-_2.jpg",
            "https://commons.wikimedia.org/wiki/File:Birchwood_Slavnoe_2012_G1.jpg",
            "https://commons.wikimedia.org/wiki/File:Honeymoon_Bay_Sunset_2.jpg",
            "https://commons.wikimedia.org/wiki/File:L%27Umbracle,_Valencia,_Spain_-_Jan_2007.jpg"};
    private static final String[] CATEGORIES={"Featured pictures of landscapes","Featured pictures of mountains","Featured pictures of forests","Featured pictures of sunsets","Featured pictures of architecture","Featured pictures of astronomy"};
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(4,TimeUnit.SECONDS)
            .readTimeout(5,TimeUnit.SECONDS).callTimeout(7,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
    private static final class Photo{String thumbnail,credit,url;}
    static final class Credit {final String label,url;Credit(String label,String url){this.label=label;this.url=url;}}
    private TimeRandomPhoto(){}

    static String offline(String seed){return SCHEME+"://"+BUILTIN+"/"+Math.floorMod(seed==null?0:seed.hashCode(),6);}
    static boolean owns(String value){
        if(value==null)return false;
        try{Uri uri=Uri.parse(value);String kind=uri.getHost(),id=uri.getLastPathSegment();
            return SCHEME.equals(uri.getScheme())&&id!=null&&uri.getPathSegments().size()==1&&value.equals(SCHEME+"://"+kind+"/"+id)&&
                    ((BUILTIN.equals(kind)&&id.matches("[0-5]"))||(LOCAL.equals(kind)&&id.matches("[0-9a-f]{32}")));
        }catch(RuntimeException invalid){return false;}
    }
    private static File file(Context context,String value){
        if(!owns(value))return null;Uri uri=Uri.parse(value);if(!LOCAL.equals(uri.getHost()))return null;
        return new File(new File(context.getFilesDir(),"time-photos"),uri.getLastPathSegment()+".jpg");
    }
    static ImageDecoder.Source source(Context context,String value){
        if(!owns(value))throw new IllegalArgumentException("图片地址无效");
        File image=file(context,value);
        return image==null?ImageDecoder.createSource(context.getResources(),OFFLINE_IMAGES[Integer.parseInt(Uri.parse(value).getLastPathSegment())]):ImageDecoder.createSource(image);
    }
    static Credit credit(Context context,String value){
        if(!owns(value))return null;Uri uri=Uri.parse(value);
        if(BUILTIN.equals(uri.getHost())){int index=Integer.parseInt(uri.getLastPathSegment());return new Credit(OFFLINE_CREDITS[index],OFFLINE_LINKS[index]);}
        try{JSONObject data=new JSONObject(context.getSharedPreferences(PREF,0).getString(uri.getLastPathSegment(),""));
            String url=data.optString("url","");if(!allowed(url,"commons.wikimedia.org"))return null;
            return new Credit(data.optString("credit","Wikimedia Commons"),url);
        }catch(Exception invalid){return null;}
    }
    /** Match the photo shown for older entries or a missing private download. */
    static Credit credit(Context context,String value,String fallbackSeed){
        if(value==null||value.isEmpty())return credit(context,offline(fallbackSeed));
        File stored=file(context,value);if(stored!=null&&!stored.isFile())return credit(context,offline(fallbackSeed));
        return credit(context,value);
    }
    static void release(Context context,String value){
        File f=file(context,value);if(f==null)return;
        new AtomicFile(f).delete();context.getSharedPreferences(PREF,0).edit().remove(Uri.parse(value).getLastPathSegment()).apply();
    }
    private static boolean allowed(String address,String... hosts){
        try{URI uri=URI.create(address);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1)return false;
            for(String host:hosts)if(host.equalsIgnoreCase(uri.getHost()))return true;
        }catch(RuntimeException ignored){}return false;
    }
    private static String metadata(JSONObject obj,String key){
        JSONObject field=obj.optJSONObject(key);if(field==null)return "";
        String value=Html.fromHtml(field.optString("value",""),Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();
        return value;
    }
    private static byte[] fetchBytes(String url,int maximum) throws IOException{
        if(Thread.currentThread().isInterrupted())throw new IOException("已取消");
        Request request=new Request.Builder().url(url).header("User-Agent","MojiVault/1.4 (https://github.com/ZhiSheep/MojiVault)").build();
        try(Response response=HTTP.newCall(request).execute()){
            if(!response.isSuccessful())throw new IOException("图片服务不可用");ResponseBody body=response.body();
            if(body==null||body.contentLength()>maximum)throw new IOException("图片过大");
            try(InputStream in=body.byteStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n,total=0;while((n=in.read(buffer))!=-1){total+=n;if(total>maximum||Thread.currentThread().isInterrupted())throw new IOException("图片过大或已取消");out.write(buffer,0,n);}return out.toByteArray();
            }
        }
    }
    /** Call on a worker thread; null means the immediate offline fallback should remain. */
    static String fetch(Context context){
        try{
            String category=CATEGORIES[(int)(Math.random()*CATEGORIES.length)];
            HttpUrl query=new HttpUrl.Builder().scheme("https").host("commons.wikimedia.org").addPathSegment("w").addPathSegment("api.php")
                .addQueryParameter("action","query").addQueryParameter("generator","categorymembers").addQueryParameter("gcmtitle","Category:"+category)
                .addQueryParameter("gcmtype","file").addQueryParameter("gcmlimit","60").addQueryParameter("prop","imageinfo")
                .addQueryParameter("iiprop","url|extmetadata|size").addQueryParameter("iiurlwidth","800").addQueryParameter("format","json").addQueryParameter("formatversion","2").build();
            JSONObject json=new JSONObject(new String(fetchBytes(query.toString(),1024*1024),StandardCharsets.UTF_8));
            JSONArray pages=json.getJSONObject("query").getJSONArray("pages");List<Photo> choices=new ArrayList<>();
            for(int i=0;i<pages.length();i++){
                JSONObject page=pages.optJSONObject(i);if(page==null)continue;String name=page.optString("title","").toLowerCase(Locale.ROOT);
                if(!(name.endsWith(".jpg")||name.endsWith(".jpeg")||name.endsWith(".png")||name.endsWith(".webp")))continue;
                JSONArray infos=page.optJSONArray("imageinfo");if(infos==null||infos.length()==0)continue;JSONObject info=infos.optJSONObject(0);if(info==null)continue;
                int w=info.optInt("width"),h=info.optInt("height");if(w<600||h<400||w/(double)h<.7||w/(double)h>2.7)continue;
                String thumbnail=info.optString("thumburl",""),url=info.optString("descriptionurl","");
                if(!allowed(thumbnail,"upload.wikimedia.org","thumb.wikimedia.org")||!allowed(url,"commons.wikimedia.org"))continue;
                JSONObject meta=info.optJSONObject("extmetadata");if(meta==null)continue;String license=metadata(meta,"LicenseShortName"),author=metadata(meta,"Artist");
                if(license.isEmpty()||license.length()>80||author.isEmpty()||author.length()>300)continue;
                Photo photo=new Photo();photo.thumbnail=thumbnail;photo.url=url;photo.credit=author+" · "+license+" · 已缩放/裁剪";choices.add(photo);
            }
            if(choices.isEmpty())return null;Collections.shuffle(choices);Photo photo=choices.get(0);
            byte[] input=fetchBytes(photo.thumbnail,3*1024*1024);BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(input,0,input.length,options);if(options.outWidth<1||options.outHeight<1)return null;
            int sample=1;while(options.outWidth/sample>1024||options.outHeight/sample>1024)sample*=2;
            options.inSampleSize=sample;options.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeByteArray(input,0,input.length,options);if(bitmap==null)return null;
            byte[] encoded;try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!bitmap.compress(Bitmap.CompressFormat.JPEG,80,out))return null;encoded=out.toByteArray();}
            finally{bitmap.recycle();}
            if(encoded.length<1||encoded.length>3*1024*1024||Thread.currentThread().isInterrupted())return null;
            String id=UUID.randomUUID().toString().replace("-","");String value=SCHEME+"://"+LOCAL+"/"+id;File target=file(context,value);
            File parent=target.getParentFile();if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))return null;
            AtomicFile atomic=new AtomicFile(target);FileOutputStream stream=null;
            try{stream=atomic.startWrite();stream.write(encoded);atomic.finishWrite(stream);stream=null;
                String credit=new JSONObject().put("credit",photo.credit).put("url",photo.url).toString();
                if(!context.getSharedPreferences(PREF,0).edit().putString(id,credit).commit()){atomic.delete();return null;}
                return value;
            }catch(Exception failure){if(stream!=null)atomic.failWrite(stream);else atomic.delete();return null;}
        }catch(Exception failure){return null;}
    }
}
