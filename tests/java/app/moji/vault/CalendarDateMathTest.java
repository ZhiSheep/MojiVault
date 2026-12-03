package app.moji.vault;

import java.time.LocalDate;
import java.time.YearMonth;

public final class CalendarDateMathTest {
    private static void equal(Object expected,Object actual){
        if(!expected.equals(actual))throw new AssertionError("expected "+expected+", got "+actual);
    }
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        LocalDate min=LocalDate.of(2024,6,15),max=LocalDate.of(2026,3,12);
        equal(min,CalendarDateMath.clamp(LocalDate.of(2023,1,1),min,max));
        equal(max,CalendarDateMath.clamp(LocalDate.of(2027,1,1),min,max));
        equal(LocalDate.of(2025,2,28),CalendarDateMath.chooseMonth(YearMonth.of(2025,2),LocalDate.of(2025,1,31),min,max));
        equal(LocalDate.of(2024,2,29),CalendarDateMath.chooseMonth(YearMonth.of(2024,2),LocalDate.of(2024,1,31),LocalDate.of(2024,1,1),max));
        equal(min,CalendarDateMath.chooseMonth(YearMonth.of(2024,6),LocalDate.of(2025,1,1),min,max));
        equal(max,CalendarDateMath.chooseMonth(YearMonth.of(2026,3),LocalDate.of(2025,1,31),min,max));
        check(!CalendarDateMath.monthInRange(YearMonth.of(2024,5),min,max));
        check(CalendarDateMath.monthInRange(YearMonth.of(2024,6),min,max));
        check(CalendarDateMath.monthInRange(YearMonth.of(2026,3),min,max));
        check(!CalendarDateMath.monthInRange(YearMonth.of(2026,4),min,max));
        equal(2016,CalendarDateMath.yearPageStart(2024));
        equal(-12,CalendarDateMath.yearPageStart(-1));
        equal(0,CalendarDateMath.monthOffset(YearMonth.of(2024,1)));
        equal(4,CalendarDateMath.monthRows(YearMonth.of(2021,2)));
        equal(6,CalendarDateMath.monthRows(YearMonth.of(2025,3)));
        boolean invalid=false;try{CalendarDateMath.clamp(min,max,min);}catch(IllegalArgumentException expected){invalid=true;}check(invalid);
        System.out.println("Calendar navigation boundaries: PASS");
    }
}
