package app.moji.vault;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Date-only calculations. A recurring date is always calculated from the original anchor. */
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

    static String cycleLabel(int cycle){
        switch(cycle){case MONTHLY:return "每月";case YEARLY:return "每年";default:return "不重复";}
    }
}
