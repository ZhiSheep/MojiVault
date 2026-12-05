package app.moji.vault;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** Validates real provider contracts and rejects invented evidence. */
public final class ReadingFeaturesTest {
    private static void expect(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static ReadingExcerpt excerpt(String text,boolean thought,long timestamp){return new ReadingExcerpt(text,"第一章",timestamp,thought,"","","");}
    private static JSONObject response(JSONObject result){return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",result.toString()))));}
    public static void main(String[] args)throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));int year=LocalDate.now().getYear();
        long first=LocalDate.of(year,1,3).atStartOfDay(ZoneId.of("UTC")).toEpochSecond();
        long second=LocalDate.of(year,1,4).atStartOfDay(ZoneId.of("UTC")).toEpochSecond();
        boolean[] daily={true};int[] requests={0};
        ContentTransport reading=(url,body,headers)->{
            expect(url.equals("https://i.weread.qq.com/api/agent/gateway"),"WeRead gateway");
            expect(headers.get("Authorization").equals("Bearer wrk-fixture"),"WeRead credential");
            expect(body.getString("api_name").equals("/readdata/detail")&&body.getString("mode").equals("annually"),"annual request");
            expect(LocalDate.ofInstant(java.time.Instant.ofEpochSecond(body.getLong("baseTime")),ZoneId.of("UTC")).getYear()==year,"annual base year");
            JSONObject value=new JSONObject().put("totalReadTime",3661).put("readDays",5)
                .put("readStat",new JSONArray().put(new JSONObject().put("stat","读过").put("counts","18本")))
                .put("readLongest",new JSONArray().put(new JSONObject().put("book",new JSONObject().put("bookId","b1").put("title","书一"))));
            if(daily[0])value.put("dailyReadTimes",new JSONObject().put(String.valueOf(first),3600).put(String.valueOf(second),0));
            requests[0]++;return new ContentResponse(200,new JSONObject().put("data",value).toString(),null);
        };
        WeReadClient client=new WeReadClient(reading);ReadingYearbook report=client.yearbook("wrk-fixture",year);
        expect(report.getTotalSeconds()==3661L,"annual total must not be recomputed from daily buckets");
        expect("18本".equals(report.getStatistics().get("读过"))&&"5天".equals(report.getStatistics().get("阅读")),"official annual statistics");
        expect(report.getDays().size()==2&&report.getDays().get(LocalDate.of(year,1,4))==0L,"explicit zero remains a known day");
        expect(!report.getDays().containsKey(LocalDate.of(year,1,5)),"absent day must remain unknown");
        expect(report.getCovers().size()==1,"annual covers");
        daily[0]=false;expect(client.yearbook("wrk-fixture",year).getDays()==null,"missing daily detail must remain absent");
        boolean badYear=false;try{client.yearbook("wrk-fixture",year+1);}catch(Exception expected){badYear=expected instanceof ContentFailure;}
        expect(badYear&&requests[0]==2,"future years must not call the provider");

        JSONObject analysis=new JSONObject()
            .put("shifts",new JSONArray().put(new JSONObject().put("title","变化").put("before","之前").put("after","后来").put("evidence_ids",new JSONArray().put("E1").put("E2")))
                .put(new JSONObject().put("title","没有依据").put("before","旧").put("after","新").put("evidence_ids",new JSONArray().put("E3").put("E99"))))
            .put("actions",new JSONArray().put(new JSONObject().put("title","试一次").put("detail","写下一个想法").put("evidence_ids",new JSONArray().put("E3")))
                .put(new JSONObject().put("title","虚构").put("detail","不应显示").put("evidence_ids",new JSONArray().put("E99"))));
        ContentTransport model=(url,body,headers)->{
            expect(url.equals("https://model.example/v1/chat/completions"),"model endpoint");
            expect(headers.get("Authorization").equals("Bearer model-secret"),"model authorization");
            expect(!body.toString().contains("wrk-fixture"),"WeRead credential must not be sent to the model");
            expect(body.getString("model").equals("example-model"),"model name");
            return new ContentResponse(200,response(analysis).toString(),null);
        };
        ReadingModelSettings settings=new ReadingModelSettings("https://model.example/v1","example-model","model-secret");
        expect(!settings.toString().contains("model-secret"),"settings string must not expose the model key");
        ReadingBook book=new ReadingBook("b1","书一","作者","","",false,false,0);
        List<ReadingExcerpt> notes=Arrays.asList(excerpt("过去的想法",true,first),excerpt("现在的想法",true,second),excerpt("书中划线",false,second));
        ReadingInsights result=new ReadingInsightsClient(model).generate(settings,book,notes,false);
        expect(result.getShifts().size()==1&&result.getActions().size()==1,"results must cite real evidence");
        expect(result.getShifts().get(0).getEvidence().size()==2,"recognition cites both thoughts");
        List<ReadingExcerpt> sameDay=Arrays.asList(excerpt("想法一",true,first),excerpt("想法二",true,first+60),excerpt("划线",false,first));
        expect(new ReadingInsightsClient(model).generate(settings,book,sameDay,false).getShifts().isEmpty(),"same-day notes must not imply a change over time");
        List<ReadingExcerpt> many=new ArrayList<>();for(int i=0;i<70;i++)many.add(excerpt("记录 "+i,false,first+i));
        ReadingInsights limited=new ReadingInsightsClient(model).generate(settings,book,many,false);
        expect(limited.getSourceCount()==60&&limited.getPartial(),"model request must be bounded and disclose truncation");
        List<ReadingExcerpt> mixed=new ArrayList<>(many);
        mixed.add(excerpt("较早的个人想法",true,first));mixed.add(excerpt("较晚的个人想法",true,second));
        List<ReadingExcerpt> chosen=ReadingInsightsKt.selectReadingEvidence(mixed);
        expect(chosen.size()==60&&chosen.stream().anyMatch(x->x.getText().equals("较早的个人想法"))&&chosen.stream().anyMatch(x->x.getText().equals("较晚的个人想法")),"a long list of highlights must not displace the oldest and newest personal thoughts");
        JSONObject old=new JSONObject().put("base","https://Model.Example:443/v1").put("key","existing-key");
        expect("existing-key".equals(ReadingInsightsKt.resolveReadingModelKey("https://model.example/other","",old)),"reuse a key only for the same HTTPS origin");
        expect("new-key".equals(ReadingInsightsKt.resolveReadingModelKey("https://other.example/v1","new-key",old)),"a new provider can use a newly entered key");
        boolean changedProvider=false;try{ReadingInsightsKt.resolveReadingModelKey("https://other.example/v1","",old);}catch(Exception expected){changedProvider=true;}
        expect(changedProvider,"changing provider must never silently transfer the old credential");
        expect(!ReadingInsightsKt.sameReadingModelOrigin("https://model.example","https://model.example:8443"),"different ports are different origins");
        boolean insecure=false;try{new ReadingModelSettings("http://model.example/v1","x","key").endpoint();}catch(Exception expected){insecure=expected instanceof ContentFailure;}
        expect(insecure,"model credentials require HTTPS");
        boolean failed=false;try{new ReadingInsightsClient((url,body,headers)->new ContentResponse(401,"",null)).generate(settings,book,notes,false);}
        catch(Exception expected){failed=expected instanceof ContentFailure&&!expected.getMessage().contains("model-secret");}
        expect(failed,"model errors must not leak secrets");
        System.out.println("PASS: annual statistics, missing days, model privacy and grounded reading insights");
    }
}
