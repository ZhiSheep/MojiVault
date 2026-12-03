package app.moji.vault;

/** Retention is measured from the first notification timestamp in 24-hour days. */
final class NotificationRetention {
    static final int FOREVER=0,DEFAULT_DAYS=7;
    private static final long DAY_MS=24L*60*60*1000;
    private NotificationRetention(){}
    static boolean supported(int days){return days==FOREVER||days==7||days==30||days==365;}
    static int normalize(int days){return supported(days)?days:DEFAULT_DAYS;}
    /** Earliest included timestamp; Long.MIN_VALUE represents no expiry. */
    static long cutoff(long now,int days){
        int value=normalize(days);if(value==FOREVER)return Long.MIN_VALUE;
        long span=value*DAY_MS;return now<Long.MIN_VALUE+span?Long.MIN_VALUE:now-span;
    }
}
