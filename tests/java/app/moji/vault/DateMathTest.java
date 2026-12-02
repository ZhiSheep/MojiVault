package app.moji.vault;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Run with javac/java; exercises local-day, exact-time and repeated-event boundaries. */
public final class DateMathTest {
    private static final ZoneId SHANGHAI=ZoneId.of("Asia/Shanghai");
    private static void equal(Object expected,Object actual){if(expected==null?actual!=null:!expected.equals(actual))throw new AssertionError("expected "+expected+", got "+actual);}
    private static void yes(boolean value){if(!value)throw new AssertionError("expected true");}
    private static void no(boolean value){if(value)throw new AssertionError("expected false");}
    public static void main(String[] args){
        LocalDate first=LocalDate.of(2027,1,31);
        equal(LocalDate.of(2027,2,28),DateMath.next(first,DateMath.MONTHLY,LocalDate.of(2027,2,1)));
        equal(LocalDate.of(2027,3,31),DateMath.next(first,DateMath.MONTHLY,LocalDate.of(2027,3,1)));
        equal(LocalDate.of(2027,2,28),DateMath.previous(first,DateMath.MONTHLY,LocalDate.of(2027,3,1)));
        equal(null,DateMath.previous(first,DateMath.MONTHLY,LocalDate.of(2027,1,30)));
        LocalDate leap=LocalDate.of(2028,2,29);
        equal(LocalDate.of(2029,2,28),DateMath.next(leap,DateMath.YEARLY,LocalDate.of(2029,2,1)));
        equal(LocalDate.of(2032,2,29),DateMath.next(leap,DateMath.YEARLY,LocalDate.of(2032,1,1)));
        LocalDate day=LocalDate.of(2026,12,2);
        Instant before=Instant.parse("2026-12-02T07:29:59Z"),exact=Instant.parse("2026-12-02T07:30:00Z");
        no(DateMath.completed(day,15*60+30,before,SHANGHAI));yes(DateMath.completed(day,15*60+30,exact,SHANGHAI));
        no(DateMath.completed(day,-1,Instant.parse("2026-12-02T15:59:59Z"),SHANGHAI));
        yes(DateMath.completed(day,-1,Instant.parse("2026-12-02T16:00:00Z"),SHANGHAI));
        equal(day,DateMath.upcoming(day,DateMath.MONTHLY,930,before,SHANGHAI));
        equal(LocalDate.of(2027,1,2),DateMath.upcoming(day,DateMath.MONTHLY,930,exact,SHANGHAI));
        equal(null,DateMath.latestCompleted(day,DateMath.MONTHLY,930,before,SHANGHAI));
        equal(day,DateMath.latestCompleted(day,DateMath.MONTHLY,930,exact,SHANGHAI));
        equal(day,DateMath.upcoming(day,DateMath.ONCE,930,exact,SHANGHAI));
        ZoneId ny=ZoneId.of("America/New_York");
        Instant gap=DateMath.at(LocalDate.of(2026,3,8),150,ny);
        equal(Instant.parse("2026-03-08T07:30:00Z"),gap);
        no(DateMath.completed(LocalDate.of(2026,3,8),-1,Instant.parse("2026-03-09T03:59:59Z"),ny));
        yes(DateMath.completed(LocalDate.of(2026,3,8),-1,Instant.parse("2026-03-09T04:00:00Z"),ny));
        long now=Instant.parse("2026-12-02T07:29:20.500Z").toEpochMilli();
        equal(39_530L,CountdownCadence.delay(now,false,Long.MAX_VALUE));
        equal(530L,CountdownCadence.delay(now,true,Long.MAX_VALUE));
        equal(2_030L,CountdownCadence.delay(now,false,now+2_000));
        equal(100L,CountdownCadence.delay(now,false,now-1));
        System.out.println("DateMath boundaries and recurrences: PASS");
    }
}
