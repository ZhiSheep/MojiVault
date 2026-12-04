package app.moji.vault;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Tracks only hashed notification keys and system timestamps, never notification contents. */
final class NotificationEventTracker {
    enum Event { BASELINE, NEW, DUPLICATE }
    private final Map<String,Long> posts=new HashMap<>();
    private final Set<String> baseline=new HashSet<>();

    void clear(){posts.clear();baseline.clear();}
    void baseline(String key,long postTime){posts.put(key,postTime);baseline.add(key);}
    Event posted(String key,long postTime){
        Long previous=posts.put(key,postTime);
        if(baseline.contains(key)&&previous!=null&&previous==postTime)return Event.BASELINE;
        baseline.remove(key);
        return previous==null||previous!=postTime?Event.NEW:Event.DUPLICATE;
    }
    void removed(String key){posts.remove(key);baseline.remove(key);}
}
