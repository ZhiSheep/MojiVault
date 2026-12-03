package app.moji.vault;

import java.time.Instant;

/** Host-side tests for expiry periods, inclusive boundaries and safe arithmetic. */
public final class NotificationRetentionTest {
    private static void equal(long expected,long actual){
        if(expected!=actual)throw new AssertionError("expected "+expected+", got "+actual);
    }
    private static void yes(boolean value){if(!value)throw new AssertionError("expected true");}
    private static void no(boolean value){if(value)throw new AssertionError("expected false");}
    private static long at(String time){return Instant.parse(time).toEpochMilli();}
    public static void main(String[] args){
        long now=at("2027-01-01T00:00:00Z");
        equal(at("2026-12-25T00:00:00Z"),NotificationRetention.cutoff(now,7));
        equal(at("2026-12-02T00:00:00Z"),NotificationRetention.cutoff(now,30));
        equal(at("2026-01-01T00:00:00Z"),NotificationRetention.cutoff(now,365));
        equal(Long.MIN_VALUE,NotificationRetention.cutoff(now,NotificationRetention.FOREVER));
        long cutoff=NotificationRetention.cutoff(now,7);
        equal(at("2026-12-25T00:00:00.001Z"),NotificationRetention.cutoff(now+1,7));
        equal(Long.MIN_VALUE,NotificationRetention.cutoff(Long.MIN_VALUE+5,7));
        equal(Long.MIN_VALUE,NotificationRetention.cutoff(Long.MIN_VALUE,365));
        equal(Long.MAX_VALUE-7L*24*60*60*1000,NotificationRetention.cutoff(Long.MAX_VALUE,7));
        for(int invalid:new int[]{-1,1,8,31,366,Integer.MIN_VALUE,Integer.MAX_VALUE}){
            no(NotificationRetention.supported(invalid));
            equal(7,NotificationRetention.normalize(invalid));
            equal(cutoff,NotificationRetention.cutoff(now,invalid));
        }
        for(int valid:new int[]{0,7,30,365}){yes(NotificationRetention.supported(valid));equal(valid,NotificationRetention.normalize(valid));}
        System.out.println("NotificationRetention periods and boundaries: PASS");
    }
}
