package app.moji.vault;

import java.time.*;
import java.util.*;

public final class ShowcaseSampleTest {
    public static void main(String[] args){
        List<SubscriptionMath.Plan> plans=new ArrayList<>();
        List<SubscriptionMath.Payment> paid=new ArrayList<>();
        YearMonth month=YearMonth.of(2026,12);
        for(int i=1;i<=21;i++){
            long cents=i==4?254:i==10?83431:i==1?71666:i==20?110331:1;
            LocalDate day=month.atDay(i);
            plans.add(new SubscriptionMath.Plan(i,"Subscription","",cents,"CNY",cents,day,
                    SubscriptionMath.Cycle.ONCE,null,i==21?day.minusDays(1):null,""));
            if(i<=18 && i!=10)paid.add(new SubscriptionMath.Payment(i,day,cents,"CNY",cents));
        }
        List<SubscriptionMath.Entry> entries=SubscriptionMath.inMonth(plans,paid,month);
        SubscriptionMath.Summary sum=SubscriptionMath.summarize(entries);
        if(entries.size()!=20||plans.size()!=21||sum.totalCny!=265698||sum.confirmedCny!=71935||sum.pendingCny()!=193763)
            throw new AssertionError("sample totals "+sum.totalCny+" "+sum.confirmedCny);
        if(entries.get(3).amountMinor!=254||entries.get(9).amountMinor!=83431)throw new AssertionError("reference entries");
        if(!"¥2,656.98".equals(SubscriptionMath.amount(sum.totalCny,"CNY")))throw new AssertionError("currency formatting");
        ZoneId zone=ZoneId.of("Asia/Shanghai");
        LocalDate due=LocalDate.of(2027,1,1);
        Instant now=Instant.parse("2026-12-01T00:00:00Z");
        long earlier=ReminderTiming.at(due,3,510,zone,now);
        if(earlier!=Instant.parse("2026-12-29T00:30:00Z").getEpochSecond())throw new AssertionError("advance");
        if(ReminderTiming.at(due,3,510,zone,Instant.ofEpochSecond(earlier+1))!=Instant.parse("2027-01-01T00:30:00Z").getEpochSecond())throw new AssertionError("fallback");
        System.out.println("Report and advance reminder timing: PASS");
    }
}
