package app.moji.vault;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Real elapsed time from creation or the preceding recurring boundary to this boundary. */
final class TimeProgressMath {
    private TimeProgressMath(){}

    /** Returns NaN when the start or occurrence is unknown or not meaningful. */
    static float fraction(long createdAt,LocalDate anchor,int cycle,int minute,LocalDate occurrence,Instant now,ZoneId zone){
        if(createdAt<=0||anchor==null||occurrence==null||now==null||zone==null||minute< -1||minute>=1440
                ||cycle<DateMath.ONCE||cycle>DateMath.YEARLY||occurrence.isBefore(anchor))return Float.NaN;
        try{
            if(cycle==DateMath.ONCE&&!occurrence.equals(anchor))return Float.NaN;
            if(cycle!=DateMath.ONCE&&!occurrence.equals(DateMath.previous(anchor,cycle,occurrence)))return Float.NaN;
            Instant start=Instant.ofEpochMilli(createdAt);
            if(cycle!=DateMath.ONCE){
                LocalDate previous=DateMath.previous(anchor,cycle,occurrence.minusDays(1));
                if(previous!=null){Instant preceding=DateMath.boundary(previous,minute,zone);if(preceding.isAfter(start))start=preceding;}
            }
            Instant end=DateMath.boundary(occurrence,minute,zone);
            if(!start.isBefore(end))return Float.NaN;
            if(!now.isAfter(start))return 0f;
            if(!now.isBefore(end))return 1f;
            return (float)(seconds(Duration.between(start,now))/seconds(Duration.between(start,end)));
        }catch(DateTimeException|ArithmeticException invalid){return Float.NaN;}
    }
    private static double seconds(Duration duration){return duration.getSeconds()+duration.getNano()/1_000_000_000d;}

    /** Progress through the current anniversary year; there is no cycle before it begins. */
    static float anniversaryFraction(LocalDate anchor,int minute,Instant now,ZoneId zone){
        if(anchor==null||now==null||zone==null||minute< -1||minute>=1440)return Float.NaN;
        try{
            LocalDate today=now.atZone(zone).toLocalDate();
            LocalDate previous=DateMath.previous(anchor,DateMath.YEARLY,today);
            if(previous==null)return Float.NaN;
            Instant start=anniversaryAt(previous,minute,zone);
            if(now.isBefore(start)){
                previous=DateMath.previous(anchor,DateMath.YEARLY,previous.minusDays(1));
                if(previous==null)return Float.NaN;
                start=anniversaryAt(previous,minute,zone);
            }
            LocalDate next=DateMath.next(anchor,DateMath.YEARLY,previous.plusDays(1));
            Instant end=anniversaryAt(next,minute,zone);
            if(!start.isBefore(end))return Float.NaN;
            return (float)Math.max(0,Math.min(1,seconds(Duration.between(start,now))/seconds(Duration.between(start,end))));
        }catch(DateTimeException|ArithmeticException invalid){return Float.NaN;}
    }
    private static Instant anniversaryAt(LocalDate date,int minute,ZoneId zone){
        return minute<0?date.atStartOfDay(zone).toInstant():DateMath.at(date,minute,zone);
    }
}
