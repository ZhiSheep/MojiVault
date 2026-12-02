package app.moji.vault;

import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Calendar calculations keep recurrences anchored to the original date. */
final class DateMath {
    static final int ONCE=0, MONTHLY=1, YEARLY=2;
    private DateMath() {}

    static LocalDate next(LocalDate anchor,int cycle,LocalDate today){
        if(cycle==ONCE||!anchor.isBefore(today))return anchor;
        if(cycle==MONTHLY){
            long months=ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(today));
            LocalDate result=anchor.plusMonths(months);
            return result.isBefore(today)?anchor.plusMonths(months+1):result;
        }
        if(cycle==YEARLY){
            long years=(long)today.getYear()-anchor.getYear();
            LocalDate result=anchor.plusYears(years);
            return result.isBefore(today)?anchor.plusYears(years+1):result;
        }
        throw new IllegalArgumentException("未知重复周期");
    }

    /** A date without a time stays active until the end of its local calendar day. */
    static boolean completed(LocalDate date,int minute,Instant now,ZoneId zone){
        return !now.isBefore(boundary(date,minute,zone));
    }

    static Instant boundary(LocalDate date,int minute,ZoneId zone){
        return minute<0?date.plusDays(1).atStartOfDay(zone).toInstant():at(date,minute,zone);
    }

    static Instant at(LocalDate date,int minute,ZoneId zone){
        return date.atTime(minute/60,minute%60).atZone(zone).toInstant();
    }

    static LocalDate upcoming(LocalDate anchor,int cycle,int minute,Instant now,ZoneId zone){
        LocalDate today=now.atZone(zone).toLocalDate();
        LocalDate result=next(anchor,cycle,today);
        if(cycle!=ONCE&&completed(result,minute,now,zone))result=next(anchor,cycle,today.plusDays(1));
        return result;
    }

    /** Most recent occurrence on or before reference, or null before the first occurrence. */
    static LocalDate previous(LocalDate anchor,int cycle,LocalDate reference){
        if(reference.isBefore(anchor))return null;
        if(cycle==ONCE)return anchor;
        long n;
        if(cycle==MONTHLY)n=ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(reference));
        else if(cycle==YEARLY)n=(long)reference.getYear()-anchor.getYear();
        else throw new IllegalArgumentException("未知重复周期");
        LocalDate result=cycle==MONTHLY?anchor.plusMonths(n):anchor.plusYears(n);
        if(result.isAfter(reference)){
            n--;if(n<0)return null;
            result=cycle==MONTHLY?anchor.plusMonths(n):anchor.plusYears(n);
        }
        return result.isBefore(anchor)?null:result;
    }

    static LocalDate latestCompleted(LocalDate anchor,int cycle,int minute,Instant now,ZoneId zone){
        LocalDate result=previous(anchor,cycle,now.atZone(zone).toLocalDate());
        if(result!=null&&!completed(result,minute,now,zone))result=previous(anchor,cycle,result.minusDays(1));
        return result;
    }

    static String cycleLabel(int cycle){
        switch(cycle){case MONTHLY:return "每月";case YEARLY:return "每年";default:return "不重复";}
    }
}
