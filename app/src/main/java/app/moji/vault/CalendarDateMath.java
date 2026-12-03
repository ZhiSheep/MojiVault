package app.moji.vault;

import java.time.LocalDate;
import java.time.YearMonth;

/** Calendar navigation is calendar-based and independent of timezone or the clock. */
final class CalendarDateMath {
    private CalendarDateMath() {}

    static LocalDate clamp(LocalDate date,LocalDate min,LocalDate max){
        if(min.isAfter(max))throw new IllegalArgumentException("日期范围无效");
        return date.isBefore(min)?min:date.isAfter(max)?max:date;
    }
    static LocalDate chooseMonth(YearMonth month,LocalDate selected,LocalDate min,LocalDate max){
        return clamp(month.atDay(Math.min(selected.getDayOfMonth(),month.lengthOfMonth())),min,max);
    }
    static boolean monthInRange(YearMonth month,LocalDate min,LocalDate max){
        return month.compareTo(YearMonth.from(min))>=0&&month.compareTo(YearMonth.from(max))<=0;
    }
    static int yearPageStart(int year){return Math.floorDiv(year,12)*12;}
    static int monthOffset(YearMonth month){return month.atDay(1).getDayOfWeek().getValue()-1;}
    static int monthRows(YearMonth month){return (monthOffset(month)+month.lengthOfMonth()+6)/7;}
}
