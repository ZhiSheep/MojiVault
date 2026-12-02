package app.moji.vault;

/** Classifies incoming text without dropping surrounding prose or opening a link. */
final class SharedText {
    static final int MAX_BODY=50_000;
    static final class Draft {
        final boolean web;
        final String title,url,body;
        Draft(boolean web,String title,String url,String body){this.web=web;this.title=title;this.url=url;this.body=body;}
    }
    private SharedText(){}

    static Draft parse(String subject,String text){
        if(text==null||text.trim().isEmpty())throw new IllegalArgumentException("没有可保存的文字");
        if(text.length()>MAX_BODY)throw new IllegalArgumentException("分享内容超过 5 万字，请缩短后重试");
        String cleanSubject=cleanTitle(subject),candidate=text.trim();
        String url=WebAddress.absolute(candidate);
        if(url!=null)return new Draft(true,cleanSubject,url,"");
        String[] lines=candidate.split("\\r?\\n",-1);
        if(lines.length==2){
            String first=lines[0].trim(),last=lines[1].trim();String secondUrl=WebAddress.absolute(last);
            if(!first.isEmpty()&&first.length()<=160&&secondUrl!=null)
                return new Draft(true,cleanTitle(first),secondUrl,"");
        }
        return new Draft(false,cleanSubject,"",text);
    }

    private static String cleanTitle(String input){
        if(input==null)return "";
        String value=input.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(value.length()<=160)return value;
        int end=Character.isHighSurrogate(value.charAt(159))?159:160;
        return value.substring(0,end);
    }
}
