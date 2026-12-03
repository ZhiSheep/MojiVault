package app.moji.vault;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public final class AnniversaryMathTest {
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        ZoneId shanghai=ZoneId.of("Asia/Shanghai");
        LocalDate day=LocalDate.of(2024,2,29);
        AnniversaryMath.Span before=AnniversaryMath.since(day,-1,Instant.parse("2024-02-28T15:59:59Z"),shanghai);
        check(!before.started&&before.days==0,"before starting date");
        AnniversaryMath.Span same=AnniversaryMath.since(day,-1,Instant.parse("2024-02-28T16:00:00Z"),shanghai);
        check(same.started&&same.days==0,"beginning of first day");
        AnniversaryMath.Span leap=AnniversaryMath.since(day,-1,Instant.parse("2025-02-28T16:00:00Z"),shanghai);
        check(leap.days==366,"leap anniversary actual elapsed days");
        AnniversaryMath.Span exact=AnniversaryMath.since(day,9*60,Instant.parse("2024-03-01T02:02:03Z"),shanghai);
        check(exact.started&&exact.days==1&&exact.hours==1&&exact.minutes==2&&exact.seconds==3,"time precision");
        ZoneId ny=ZoneId.of("America/New_York");
        LocalDate dst=LocalDate.of(2026,3,8);
        Instant next=Instant.parse("2026-03-09T05:30:00Z");
        check(AnniversaryMath.since(dst,-1,next,ny).days==1,"calendar day across DST");
        AnniversaryMath.Span clock=AnniversaryMath.since(dst,90,next,ny);
        check(clock.days==0&&clock.hours==23,"elapsed hours across DST");
        try{AnniversaryMath.since(day,1440,next,shanghai);throw new AssertionError("invalid time accepted");}
        catch(IllegalArgumentException expected){}
        System.out.println("AnniversaryMathTest: PASS");
    }
}
