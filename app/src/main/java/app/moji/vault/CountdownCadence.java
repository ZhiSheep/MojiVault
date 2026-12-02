package app.moji.vault;

/** Align visible countdown updates while never sleeping through a pending deadline. */
final class CountdownCadence {
    private CountdownCadence(){}
    static long delay(long now,boolean seconds,long boundary){
        long period=seconds?1_000:60_000;
        long delay=period-Math.floorMod(now,period)+30;
        if(boundary!=Long.MAX_VALUE)delay=Math.min(delay,Math.max(100,boundary-now+30));
        return Math.max(100,delay);
    }
}
