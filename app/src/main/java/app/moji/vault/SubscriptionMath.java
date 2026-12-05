package app.moji.vault;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Calendar and money calculations do not query providers or infer payments. */
final class SubscriptionMath {
    enum Cycle { ONCE, WEEKLY, MONTHLY, QUARTERLY, YEARLY }
    static final class Plan {
        final long id,amountMinor;final Long cnyMinor,walletId;
        final String name,brand,currency,note;final LocalDate first,end;final Cycle cycle;
        final List<Pause> pauses=new ArrayList<>();
        Plan(long id,String name,String brand,long amountMinor,String currency,Long cnyMinor,LocalDate first,Cycle cycle,Long walletId,LocalDate end,String note){
            this.id=id;this.name=name;this.brand=brand;this.amountMinor=amountMinor;this.currency=currency;this.cnyMinor=cnyMinor;
            this.first=first;this.cycle=cycle;this.walletId=walletId;this.end=end;this.note=note;
        }
        boolean active(){return end==null;}
    }
    static final class Pause {
        final LocalDate start,end;
        Pause(LocalDate start,LocalDate end){this.start=start;this.end=end;}
        boolean contains(LocalDate date){return !date.isBefore(start)&&!date.isAfter(end);}
    }
    static final class Wallet {
        final long id,balanceMinor;final Long cnyMinor;final String name,currency,brand;final boolean dark;
        Wallet(long id,String name,String currency,long balanceMinor,Long cnyMinor,String brand,boolean dark){
            this.id=id;this.name=name;this.currency=currency;this.balanceMinor=balanceMinor;this.cnyMinor=cnyMinor;this.brand=brand;this.dark=dark;
        }
    }
    static final class Payment {
        final long planId,amountMinor;final LocalDate date;final String currency;final Long cnyMinor;
        Payment(long planId,LocalDate date,long amountMinor,String currency,Long cnyMinor){this.planId=planId;this.date=date;this.amountMinor=amountMinor;this.currency=currency;this.cnyMinor=cnyMinor;}
        String key(){return SubscriptionMath.key(planId,date);}
    }
    static final class Entry {
        final Plan plan;final LocalDate date;final boolean paid;final long amountMinor;final String currency;final Long cnyMinor;
        Entry(Plan plan,LocalDate date,Payment payment){this.plan=plan;this.date=date;paid=payment!=null;
            amountMinor=paid?payment.amountMinor:plan.amountMinor;currency=paid?payment.currency:plan.currency;cnyMinor=paid?payment.cnyMinor:plan.cnyMinor;}
        String key(){return SubscriptionMath.key(plan.id,date);}
    }
    static final class Summary {
        final long totalCny,confirmedCny;final int unconverted,count;
        Summary(long totalCny,long confirmedCny,int unconverted,int count){this.totalCny=totalCny;this.confirmedCny=confirmedCny;this.unconverted=unconverted;this.count=count;}
        long pendingCny(){return totalCny-confirmedCny;}
    }
    private SubscriptionMath(){}
    static String key(long id,LocalDate date){return id+":"+date;}
    private static int months(Cycle cycle){switch(cycle){case MONTHLY:return 1;case QUARTERLY:return 3;case YEARLY:return 12;default:return 0;}}
    private static LocalDate monthlyDate(Plan plan,YearMonth month){return month.atDay(Math.min(plan.first.getDayOfMonth(),month.lengthOfMonth()));}
    private static boolean allowed(Plan plan,LocalDate date){
        if(date.isBefore(plan.first)||(plan.end!=null&&date.isAfter(plan.end)))return false;
        for(Pause pause:plan.pauses)if(pause.contains(date))return false;
        return true;
    }
    static List<Entry> inMonth(List<Plan> plans,List<Payment> payments,YearMonth month){
        Map<String,Payment> confirmed=new HashMap<>();for(Payment p:payments)confirmed.put(p.key(),p);
        List<Entry> out=new ArrayList<>();LocalDate start=month.atDay(1),end=month.atEndOfMonth();
        for(Plan plan:plans){
            if(plan.cycle==Cycle.ONCE){if(YearMonth.from(plan.first).equals(month)&&allowed(plan,plan.first))out.add(new Entry(plan,plan.first,confirmed.get(key(plan.id,plan.first))));continue;}
            if(plan.cycle==Cycle.WEEKLY){
                long days=ChronoUnit.DAYS.between(plan.first,start);long weeks=days<=0?0:(days+6)/7;
                LocalDate date=plan.first.plusWeeks(weeks);
                while(!date.isAfter(end)){if(allowed(plan,date))out.add(new Entry(plan,date,confirmed.get(key(plan.id,date))));date=date.plusWeeks(1);}
                continue;
            }
            long difference=ChronoUnit.MONTHS.between(YearMonth.from(plan.first),month);int step=months(plan.cycle);
            if(difference>=0&&step>0&&difference%step==0){LocalDate date=monthlyDate(plan,month);
                if(allowed(plan,date))out.add(new Entry(plan,date,confirmed.get(key(plan.id,date))));}
        }
        // Keep confirmed history visible even if a plan's schedule is edited later.
        java.util.Set<String> present=new java.util.HashSet<>();for(Entry e:out)present.add(e.key());
        Map<Long,Plan> byId=new HashMap<>();for(Plan p:plans)byId.put(p.id,p);
        for(Payment payment:payments){Plan p=byId.get(payment.planId);if(p!=null&&YearMonth.from(payment.date).equals(month)&&present.add(payment.key()))out.add(new Entry(p,payment.date,payment));}
        out.sort(Comparator.comparing((Entry x)->x.date).thenComparing(x->x.plan.name,String.CASE_INSENSITIVE_ORDER).thenComparingLong(x->x.plan.id));
        return out;
    }
    static LocalDate next(Plan plan,LocalDate today){
        LocalDate candidate=nextScheduled(plan,today);
        while(candidate!=null){
            LocalDate resume=null;for(Pause pause:plan.pauses)if(pause.contains(candidate)){resume=pause.end.plusDays(1);break;}
            if(resume==null)return candidate;candidate=nextScheduled(plan,resume);
        }
        return null;
    }
    private static LocalDate nextScheduled(Plan plan,LocalDate today){
        if(!plan.active())return null;
        if(!today.isAfter(plan.first))return plan.first;
        if(plan.cycle==Cycle.ONCE)return null;
        if(plan.cycle==Cycle.WEEKLY){long days=ChronoUnit.DAYS.between(plan.first,today);return plan.first.plusWeeks((days+6)/7);}
        int step=months(plan.cycle);if(step==0)return null;
        long diff=ChronoUnit.MONTHS.between(YearMonth.from(plan.first),YearMonth.from(today));
        long amount=(diff/step)*step;YearMonth month=YearMonth.from(plan.first).plusMonths(amount);
        LocalDate candidate=monthlyDate(plan,month);
        if(candidate.isBefore(today))candidate=monthlyDate(plan,month.plusMonths(step));
        return candidate;
    }
    static List<Entry> upcoming(List<Plan> plans,List<Payment> payments,LocalDate today){
        Map<String,Payment> confirmed=new HashMap<>();for(Payment p:payments)confirmed.put(p.key(),p);
        List<Entry> out=new ArrayList<>();for(Plan plan:plans){LocalDate date=next(plan,today);
            while(date!=null&&confirmed.containsKey(key(plan.id,date)))date=next(plan,date.plusDays(1));
            if(date!=null)out.add(new Entry(plan,date,null));}
        out.sort(Comparator.comparing((Entry x)->x.date).thenComparing(x->x.plan.name,String.CASE_INSENSITIVE_ORDER).thenComparingLong(x->x.plan.id));return out;
    }
    static Summary summarize(List<Entry> entries){
        long total=0,paid=0;int missing=0;for(Entry entry:entries){
            if(entry.cnyMinor==null){missing++;continue;}total=Math.addExact(total,entry.cnyMinor);if(entry.paid)paid=Math.addExact(paid,entry.cnyMinor);
        }
        return new Summary(total,paid,missing,entries.size());
    }
    static long parseAmount(String value,String currency,boolean negative){
        String text=value==null?"":value.trim();if(text.length()>24||!text.matches(negative?"-?\\d+(\\.\\d+)?":"\\d+(\\.\\d+)?"))throw new IllegalArgumentException("请输入有效金额");
        int digits=fractionDigits(currency);
        try{
            BigDecimal amount=new BigDecimal(text).setScale(digits,RoundingMode.UNNECESSARY);
            if(amount.abs().compareTo(new BigDecimal("100000000"))>0)throw new IllegalArgumentException("金额过大");
            return amount.movePointRight(digits).longValueExact();
        }catch(ArithmeticException ex){throw new IllegalArgumentException(digits==0?"该币种不使用小数":"最多保留两位小数");}
    }
    static int fractionDigits(String currency){int value=Currency.getInstance(currency).getDefaultFractionDigits();return value<0?2:value;}
    static String amount(long minor,String currency){
        int digits=fractionDigits(currency);NumberFormat f=NumberFormat.getNumberInstance(Locale.CHINA);f.setMinimumFractionDigits(digits);f.setMaximumFractionDigits(digits);
        String symbol;switch(currency){case "CNY":symbol="¥";break;case "USD":symbol="$";break;case "EUR":symbol="€";break;
            case "GBP":symbol="£";break;case "HKD":symbol="HK$";break;case "TRY":symbol="₺";break;case "JPY":symbol="JP¥";break;default:symbol=currency+" ";}
        BigDecimal value=BigDecimal.valueOf(minor,digits);
        return (minor<0?"-":"")+symbol+f.format(value.abs());
    }
    static String editable(long minor,String currency){return BigDecimal.valueOf(minor,fractionDigits(currency)).toPlainString();}
}
