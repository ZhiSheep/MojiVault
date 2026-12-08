package app.moji.vault;

import java.text.Normalizer;
import java.util.Locale;

final class VaultSearch {
    static int identity(String query,VaultStore.Account a) {
        String q=fold(query);
        if(q.isEmpty())return 1;
        String service=fold(a.service),user=fold(a.user),website=fold(a.website);
        if(service.equals(q)||user.equals(q)||website.equals(q))return 100;
        if(service.startsWith(q)||user.startsWith(q)||website.startsWith(q))return 85;
        if(service.contains(q)||user.contains(q)||website.contains(q))return 75;
        if(q.length()<4||q.length()>100)return 0;
        for(String field:new String[]{service,user}) {
            if(close(q,field))return 50;
            for(String token:field.split("[^\\p{L}\\p{N}]+"))if(close(q,token))return 48;
        }
        return 0;
    }

    static int fragment(String needle,String value,boolean allowTypos) {
        if(needle.codePointCount(0,needle.length())<3)return 0;
        if(needle.equals(value))return 100;
        if(value.contains(needle))return 80;
        if(!allowTypos)return 0;
        int[] word=needle.codePoints().toArray();
        if(word.length<5||word.length>64)return 0;
        int limit=word.length>=9?2:1;
        int[] before=new int[word.length+1],prev=new int[word.length+1],row=new int[word.length+1];
        for(int j=0;j<=word.length;j++)prev[j]=j;
        int prior=-1,best=limit+1;
        for(int pos=0;pos<value.length();){
            int c=value.codePointAt(pos);pos+=Character.charCount(c);
            row[0]=0; // A match may start at any position in the stored password.
            for(int j=1;j<=word.length;j++){
                int score=Math.min(Math.min(row[j-1]+1,prev[j]+1),prev[j-1]+(word[j-1]==c?0:1));
                if(j>1&&prior==word[j-1]&&c==word[j-2])score=Math.min(score,before[j-2]+1);
                row[j]=score;
            }
            best=Math.min(best,row[word.length]);
            int[] tmp=before;before=prev;prev=row;row=tmp;prior=c;
        }
        return best<=limit?45-best:0;
    }

    private static String fold(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();}

    // One substitution/insertion/deletion or adjacent swap for normal account identifiers.
    private static boolean close(String a,String b){
        int n=a.length(),m=b.length();
        if(Math.abs(n-m)>1 || b.isEmpty())return false;
        int i=0;
        while(i<Math.min(n,m)&&a.charAt(i)==b.charAt(i))i++;
        if(i==Math.min(n,m))return true;
        if(n==m) {
            if(a.regionMatches(i+1,b,i+1,n-i-1))return true;
            return i+1<n && a.charAt(i)==b.charAt(i+1)&&a.charAt(i+1)==b.charAt(i)
                    && a.regionMatches(i+2,b,i+2,n-i-2);
        }
        return n>m?a.regionMatches(i+1,b,i,n-i-1):b.regionMatches(i+1,a,i,m-i-1);
    }
    private VaultSearch(){}
}
