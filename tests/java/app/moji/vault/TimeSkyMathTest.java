package app.moji.vault;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public final class TimeSkyMathTest {
    private static void close(float expected,float actual){
        if(Float.isNaN(actual)||Math.abs(expected-actual)>0.00001f)throw new AssertionError("expected "+expected+", got "+actual);
    }
    private static void unknown(float value){if(!Float.isNaN(value))throw new AssertionError("unknown progress must not draw a sun");}
    public static void main(String[] args){
        close(1f,TimeSkyMath.remainingHeight(0f));
        close(.5f,TimeSkyMath.remainingHeight(.5f));
        close(0f,TimeSkyMath.remainingHeight(1f));
        close(1f,TimeSkyMath.remainingHeight(-1f));
        close(0f,TimeSkyMath.remainingHeight(2f));
        unknown(TimeSkyMath.remainingHeight(Float.NaN));
        unknown(TimeSkyMath.remainingHeight(Float.POSITIVE_INFINITY));
        unknown(TimeSkyMath.remainingHeight(Float.NEGATIVE_INFINITY));

        ZoneId zone=ZoneId.of("Asia/Shanghai");LocalDate due=LocalDate.of(2027,1,2);
        long start=Instant.parse("2027-01-01T01:00:00Z").toEpochMilli();
        Instant half=Instant.parse("2027-01-01T13:00:00Z");
        // Midnight at the end of the chosen day is the boundary for an all-day event.
        long allDayStart=Instant.parse("2027-01-01T16:00:00Z").toEpochMilli();
        close(.5f,TimeSkyMath.remainingHeight(TimeProgressMath.fraction(allDayStart,due,DateMath.ONCE,-1,due,Instant.parse("2027-01-02T04:00:00Z"),zone)));
        close(.5f,TimeSkyMath.remainingHeight(TimeProgressMath.fraction(start,due,DateMath.ONCE,540,due,half,zone)));
        unknown(TimeSkyMath.remainingHeight(TimeProgressMath.fraction(0,due,DateMath.ONCE,540,due,half,zone)));
        System.out.println("TimeSkyMath sunset, boundaries and unknown progress: PASS");
    }
}
