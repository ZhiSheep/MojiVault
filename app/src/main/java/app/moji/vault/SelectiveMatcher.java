package app.moji.vault;

import java.text.Normalizer;
import java.util.Locale;

/** Deterministic, literal matching; does not parse expressions or transmit content. */
final class SelectiveMatcher {
    private SelectiveMatcher(){}
    static String normalize(String value){
        return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
    }
    static boolean matches(String kind,String value,String title,String sender,String body){
        return normalizedMatches(kind,normalize(value),normalize(title),normalize(sender),normalize(body));
    }
    static boolean normalizedMatches(String kind,String target,String t,String s,String b){
        if(target.isEmpty())return false;
        if("name".equals(kind))return (!t.isEmpty()&&t.equals(target))||(!s.isEmpty()&&s.equals(target));
        if("keyword".equals(kind))return t.contains(target)||s.contains(target)||b.contains(target);
        return false;
    }
}
