package app.moji.vault;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

final class ReminderTiming {
    static long at(LocalDate due,int days,int minute,ZoneId zone,Instant now) {
        long advance=due.minusDays(days).atTime(minute/60,minute%60).atZone(zone).toEpochSecond();
        return advance > now.getEpochSecond() ? advance : due.atTime(minute/60,minute%60).atZone(zone).toEpochSecond();
    }
}
