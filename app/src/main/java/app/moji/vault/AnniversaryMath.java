package app.moji.vault;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Elapsed time from a chosen moment, independent of countdown recurrence. */
final class AnniversaryMath {
    private AnniversaryMath(){}

    static final class Span {
        final boolean started;
        final long days;
        final int hours,minutes,seconds;
        Span(boolean started,long days,int hours,int minutes,int seconds){
            this.started=started;this.days=days;this.hours=hours;this.minutes=minutes;this.seconds=seconds;
        }
    }

    /** Date-only anniversaries count local calendar days; timed ones use elapsed seconds. */
    static Span since(LocalDate anchor,int minute,Instant now,ZoneId zone){
        if(anchor==null||now==null||zone==null||minute< -1||minute>=24*60)
            throw new IllegalArgumentException("无效的纪念日");
        Instant start=minute<0?anchor.atStartOfDay(zone).toInstant():DateMath.at(anchor,minute,zone);
        if(now.isBefore(start))return new Span(false,0,0,0,0);
        if(minute<0)return new Span(true,ChronoUnit.DAYS.between(anchor,now.atZone(zone).toLocalDate()),0,0,0);
        long seconds=Duration.between(start,now).getSeconds();
        return new Span(true,seconds/86400,(int)((seconds%86400)/3600),(int)((seconds%3600)/60),(int)(seconds%60));
    }
}
