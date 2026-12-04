package app.moji.vault;

/** Empty legacy image values retain their existing fallback; this marks an explicit no-image choice. */
final class TimeImageChoice {
    static final String NONE="moji-image://none";
    private TimeImageChoice(){}
    static boolean isNone(String value){return NONE.equals(value);}
}
