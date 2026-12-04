package app.moji.vault;

/** The sun's height represents remaining progress, not the device's real-world sunlight. */
final class TimeSkyMath {
    private TimeSkyMath(){}

    static float remainingHeight(float elapsed){
        if(Float.isNaN(elapsed)||Float.isInfinite(elapsed))return Float.NaN;
        return 1f-Math.max(0f,Math.min(1f,elapsed));
    }
}
