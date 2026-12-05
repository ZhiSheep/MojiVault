package app.moji.vault;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SubscriptionMathTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static SubscriptionMath.Plan plan(long id,String first,SubscriptionMath.Cycle cycle,Long cny,LocalDate end){
        return new SubscriptionMath.Plan(id,"Book","wave",1000,"USD",cny,LocalDate.parse(first),cycle,null,end,"");
    }
    private static List<SubscriptionMath.Entry> entries(SubscriptionMath.Plan p,String month){return SubscriptionMath.inMonth(Collections.singletonList(p),Collections.emptyList(),YearMonth.parse(month));}
    private static void fails(Runnable r){try{r.run();throw new AssertionError("expected invalid amount");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        SubscriptionMath.Plan month=plan(1,"2024-01-31",SubscriptionMath.Cycle.MONTHLY,7000L,null);
        check(entries(month,"2024-02").get(0).date.toString().equals("2024-02-29"),"leap month");
        check(entries(month,"2024-03").get(0).date.toString().equals("2024-03-31"),"anchor preserved");
        check(entries(month,"2025-02").get(0).date.toString().equals("2025-02-28"),"short month");
        SubscriptionMath.Plan year=plan(2,"2024-02-29",SubscriptionMath.Cycle.YEARLY,7000L,null);
        check(entries(year,"2025-02").get(0).date.toString().equals("2025-02-28"),"yearly leap");
        check(entries(year,"2028-02").get(0).date.toString().equals("2028-02-29"),"yearly original day");
        SubscriptionMath.Plan week=plan(3,"2026-12-30",SubscriptionMath.Cycle.WEEKLY,null,null);
        check(entries(week,"2027-01").get(0).date.toString().equals("2027-01-06"),"weekly across year");
        SubscriptionMath.Plan once=plan(4,"2032-12-01",SubscriptionMath.Cycle.ONCE,null,null);
        check(SubscriptionMath.next(once,LocalDate.parse("2026-12-01")).equals(once.first),"far future one-time");
        check(SubscriptionMath.next(once,LocalDate.parse("2032-12-02"))==null,"past one-time");
        SubscriptionMath.Plan stopped=plan(5,"2026-10-01",SubscriptionMath.Cycle.MONTHLY,7000L,LocalDate.parse("2026-11-15"));
        check(entries(stopped,"2026-11").size()==1&&entries(stopped,"2026-12").isEmpty(),"deactivation history");
        SubscriptionMath.Plan resumed=plan(6,"2024-01-31",SubscriptionMath.Cycle.MONTHLY,7000L,null);
        resumed.pauses.add(new SubscriptionMath.Pause(LocalDate.parse("2024-02-01"),LocalDate.parse("2024-03-30")));
        check(entries(resumed,"2024-02").isEmpty()&&entries(resumed,"2024-03").size()==1,"reactivation must not create bills for the paused interval");
        check(SubscriptionMath.next(resumed,LocalDate.parse("2024-02-01")).equals(LocalDate.parse("2024-03-31")),"upcoming dates skip paused periods");
        SubscriptionMath.Payment payment=new SubscriptionMath.Payment(1,LocalDate.parse("2024-02-29"),1000,"USD",7000L);
        SubscriptionMath.Plan edited=new SubscriptionMath.Plan(1,"Book","wave",2000,"USD",15000L,LocalDate.parse("2024-01-15"),SubscriptionMath.Cycle.MONTHLY,null,null,"");
        List<SubscriptionMath.Entry> history=SubscriptionMath.inMonth(Collections.singletonList(edited),Collections.singletonList(payment),YearMonth.parse("2024-02"));
        check(history.size()==2&&history.get(1).paid&&history.get(1).cnyMinor==7000L&&history.get(0).cnyMinor==15000L,"confirmed snapshots survive edits");
        SubscriptionMath.Payment today=new SubscriptionMath.Payment(1,LocalDate.parse("2024-03-31"),1000,"USD",7000L);
        check(SubscriptionMath.upcoming(Collections.singletonList(month),Collections.singletonList(today),today.date).get(0).date.toString().equals("2024-04-30"),"skip confirmed occurrence");
        SubscriptionMath.Summary s=SubscriptionMath.summarize(Arrays.asList(new SubscriptionMath.Entry(month,today.date,today),new SubscriptionMath.Entry(week,LocalDate.parse("2027-01-06"),null)));
        check(s.totalCny==7000&&s.confirmedCny==7000&&s.unconverted==1,"never sum unconverted currencies");
        check(SubscriptionMath.parseAmount("12.30","CNY",false)==1230,"decimal amount");
        check(SubscriptionMath.parseAmount("-9.40","USD",true)==-940,"negative wallet balance");
        check(SubscriptionMath.amount(-940,"USD").equals("-$9.40"),"negative amounts put the sign before the currency symbol");
        check(SubscriptionMath.parseAmount("100","JPY",false)==100,"zero decimal currency");
        fails(()->SubscriptionMath.parseAmount("1.001","CNY",false));fails(()->SubscriptionMath.parseAmount("1.1","JPY",false));
        fails(()->SubscriptionMath.parseAmount("-1","CNY",false));fails(()->SubscriptionMath.parseAmount("999999999999999999","CNY",false));
        System.out.println("SubscriptionMathTest passed");
    }
}
