package app.moji.vault;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public final class TimeProgressMathTest {
    private static final ZoneId UTC=ZoneId.of("UTC");
    private static Instant instant(String text){return Instant.parse(text);}
    private static LocalDate day(String text){return LocalDate.parse(text);}
    private static void close(float expected,float actual){
        if(Float.isNaN(actual)||Math.abs(expected-actual)>0.00001f)throw new AssertionError("expected "+expected+", got "+actual);
    }
    private static void unknown(float value){if(!Float.isNaN(value))throw new AssertionError("expected unknown, got "+value);}
    public static void main(String[] args){
        LocalDate once=day("2027-01-11");long created=instant("2027-01-01T00:00:00Z").toEpochMilli();
        close(.5f,TimeProgressMath.fraction(created,once,DateMath.ONCE,0,once,instant("2027-01-06T00:00:00Z"),UTC));
        close(0f,TimeProgressMath.fraction(created,once,DateMath.ONCE,0,once,instant("2026-12-01T00:00:00Z"),UTC));
        close(1f,TimeProgressMath.fraction(created,once,DateMath.ONCE,0,once,instant("2028-01-01T00:00:00Z"),UTC));
        unknown(TimeProgressMath.fraction(0,once,DateMath.ONCE,0,once,instant("2027-01-06T00:00:00Z"),UTC));
        unknown(TimeProgressMath.fraction(instant("2027-01-11T00:00:00Z").toEpochMilli(),once,DateMath.ONCE,0,once,instant("2027-01-11T00:00:00Z"),UTC));
        unknown(TimeProgressMath.fraction(created,once,DateMath.ONCE,0,day("2027-01-12"),instant("2027-01-06T00:00:00Z"),UTC));
        LocalDate monthly=day("2027-01-31"),march=day("2027-03-31");
        close(15f/31f,TimeProgressMath.fraction(instant("2027-01-01T00:00:00Z").toEpochMilli(),monthly,DateMath.MONTHLY,540,march,instant("2027-03-15T09:00:00Z"),UTC));
        close(5f/21f,TimeProgressMath.fraction(instant("2027-03-10T09:00:00Z").toEpochMilli(),monthly,DateMath.MONTHLY,540,march,instant("2027-03-15T09:00:00Z"),UTC));
        close(.5f,TimeProgressMath.fraction(created,monthly,DateMath.MONTHLY,-1,day("2027-02-28"),instant("2027-02-15T00:00:00Z"),UTC));
        unknown(TimeProgressMath.fraction(created,monthly,DateMath.MONTHLY,540,day("2027-03-30"),instant("2027-03-15T09:00:00Z"),UTC));
        LocalDate leap=day("2028-02-29"),nextYear=day("2029-02-28");
        close(182f/365f,TimeProgressMath.fraction(created,leap,DateMath.YEARLY,0,nextYear,instant("2028-08-29T00:00:00Z"),UTC));
        ZoneId ny=ZoneId.of("America/New_York");LocalDate spring=day("2026-03-08"),fall=day("2026-11-01");
        close(.5f,TimeProgressMath.fraction(instant("2026-03-08T05:00:00Z").toEpochMilli(),spring,DateMath.ONCE,-1,spring,instant("2026-03-08T16:30:00Z"),ny));
        close(.5f,TimeProgressMath.fraction(instant("2026-11-01T04:00:00Z").toEpochMilli(),fall,DateMath.ONCE,-1,fall,instant("2026-11-01T16:30:00Z"),ny));
        unknown(TimeProgressMath.fraction(created,once,DateMath.ONCE,1440,once,instant("2027-01-06T00:00:00Z"),UTC));
        LocalDate anniversary=day("2024-02-29");
        unknown(TimeProgressMath.anniversaryFraction(anniversary,-1,instant("2024-02-28T23:59:59Z"),UTC));
        close(0f,TimeProgressMath.anniversaryFraction(anniversary,-1,instant("2024-02-29T00:00:00Z"),UTC));
        close(182f/365f,TimeProgressMath.anniversaryFraction(anniversary,-1,instant("2024-08-29T00:00:00Z"),UTC));
        close(0f,TimeProgressMath.anniversaryFraction(anniversary,540,instant("2025-02-28T09:00:00Z"),UTC));
        unknown(TimeProgressMath.anniversaryFraction(anniversary,1440,instant("2025-02-28T09:00:00Z"),UTC));
        System.out.println("TimeProgressMath creation, recurrences and DST: PASS");
    }
}
