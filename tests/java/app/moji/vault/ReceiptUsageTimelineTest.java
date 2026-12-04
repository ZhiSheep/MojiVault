package app.moji.vault;

import java.util.Arrays;
import java.util.List;

public final class ReceiptUsageTimelineTest {
    private static void expect(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        List<ReceiptUsageTimeline.Event> events=Arrays.asList(
            new ReceiptUsageTimeline.Event(90,"a",1),
            new ReceiptUsageTimeline.Event(110,"a",1),
            new ReceiptUsageTimeline.Event(120,"a",2),
            new ReceiptUsageTimeline.Event(130,"b",1),
            new ReceiptUsageTimeline.Event(140,"",3),
            new ReceiptUsageTimeline.Event(160,"c",1),
            new ReceiptUsageTimeline.Event(220,"c",2),
            new ReceiptUsageTimeline.Event(170,"orphan",2));
        List<ReceiptUsageTimeline.Session> s=ReceiptUsageTimeline.sessions(events,100,200);
        expect(s.size()==3,"expected three sessions, got "+s.size());
        expect(s.get(0).pkg.equals("a")&&s.get(0).start==100&&s.get(0).end==120,"midnight clipping or duplicate resume");
        expect(s.get(1).pkg.equals("b")&&s.get(1).start==130&&s.get(1).end==140,"screen-off closes the active session");
        expect(s.get(2).pkg.equals("c")&&s.get(2).start==160&&s.get(2).end==200,"end-of-day clipping");
        expect(ReceiptUsageTimeline.sessions(events,200,200).isEmpty(),"empty interval");
        System.out.println("ReceiptUsageTimeline boundaries, duplicate events and screen-off: PASS");
    }
}
