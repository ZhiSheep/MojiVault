package app.moji.vault;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts the system's transient activity events into bounded, best-effort sessions. */
final class ReceiptUsageTimeline {
    static final int RESUME=1, PAUSE=2, RESET=3;
    static final class Event {
        final long at; final String pkg; final int type;
        Event(long at,String pkg,int type){this.at=at;this.pkg=pkg;this.type=type;}
    }
    static final class Session {
        final long start,end; final String pkg;
        Session(long start,long end,String pkg){this.start=start;this.end=end;this.pkg=pkg;}
    }
    private ReceiptUsageTimeline(){}
    static List<Session> sessions(List<Event> input,long start,long end){
        List<Session> result=new ArrayList<>();
        if(end<=start)return result;
        List<Event> events=new ArrayList<>(input);events.sort(Comparator.comparingLong(e->e.at));
        Map<String,Long> active=new LinkedHashMap<>();
        for(Event event:events){
            if(event.at>=end)break;
            if(event.type==RESET){
                for(Map.Entry<String,Long> open:active.entrySet())close(result,open.getKey(),open.getValue(),event.at,start,end);
                active.clear();
            }else if(event.pkg!=null&&!event.pkg.isEmpty()){
                if(event.type==RESUME)active.putIfAbsent(event.pkg,event.at);
                else if(event.type==PAUSE){Long opened=active.remove(event.pkg);if(opened!=null)close(result,event.pkg,opened,event.at,start,end);}
            }
        }
        for(Map.Entry<String,Long> open:active.entrySet())close(result,open.getKey(),open.getValue(),end,start,end);
        result.sort(Comparator.comparingLong((Session s)->s.start).thenComparing(s->s.pkg));
        return result;
    }
    private static void close(List<Session> out,String pkg,long from,long to,long start,long end){
        long left=Math.max(from,start),right=Math.min(to,end);
        if(right>left)out.add(new Session(left,right,pkg));
    }
}
