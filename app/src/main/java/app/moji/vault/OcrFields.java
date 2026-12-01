package app.moji.vault;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Suggestions from visible labels. Ambiguous or concealed values are left for review. */
final class OcrFields {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String SERVICE = "服務名稱|網站名稱|應用名稱|平台名稱|服務|網站|應用|網址|服务名称|网站名称|应用名称|平台名称|站点名称|服务|网站|应用|平台|站点|网址|site name|website|service|app name|site|url";
    private static final String USER = "登入帳號|登入帳戶|登錄帳號|電子郵件|電子信箱|用戶名稱|用戶名|帳號|帳戶|郵箱|登录账号|登录帐号|登录账户|电子邮件|电子邮箱|手机号码|账号名称|用户名|手机号|邮箱|账号|帐号|账户|user ?name|e-?mail(?: address)?|login id|user id|account|phone";
    private static final String PASSWORD = "登入密碼|登錄密碼|帳戶密碼|login password|account password|登录密码|账户密码|帐号密码|账号密码|密碼|密码|pass[ -]?word|passcode|pwd";
    private static final String LABELS = "(?:(?:" + SERVICE + ")|(?:" + USER + ")|(?:" + PASSWORD + "))";
    private static final Pattern LABEL = Pattern.compile("^(" + LABELS + ")(?:[ \\t]*[：:＝=][ \\t]*|[ \\t]+|$)(.*)$", FLAGS);
    private static final Pattern INLINE = Pattern.compile("[ \\t]{2,}(?=" + LABELS + "[ \\t]*[：:＝=])", FLAGS);
    private static final Pattern SERVICE_LABEL = Pattern.compile("^(?:" + SERVICE + ")$", FLAGS);
    private static final Pattern USER_LABEL = Pattern.compile("^(?:" + USER + ")$", FLAGS);
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@：:]{1,100}@[^\\s@：:]+\\.[^\\s@：:]+$");
    private static final Pattern WEB = Pattern.compile("(?i)^(?:https?://)?(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,63}(?::[0-9]+)?(?:[/?#][^\\s]*)?$");
    private static final Pattern HIDDEN = Pattern.compile("[•●◦◉∙·]{2,}|[*＊]{3,}");
    private static final Pattern UI = Pattern.compile("^(登录|登入|注册|返回|复制|显示|隐藏|取消|确定|找回密码|忘记密码|记住密码|保存密码|登录信息|账号信息|账号密码|账户详情|账户信息|密码管理器|credentials?|sign ?in|log ?in|sign ?up|copy|show|hide|forgot password|remember me|account details|login details|password manager|passwords?)$", FLAGS);

    final String service, user, password;
    private OcrFields(String service, String user, String password) {
        this.service=service; this.user=user; this.password=password;
    }

    static OcrFields parse(List<String> input) {
        List<String> lines=new ArrayList<>();
        for (String original : input) {
            if (original == null || original.length() > 4096) continue;
            for (String part : INLINE.split(original.trim())) {
                if (!part.isEmpty()) lines.add(part.trim());
                if (lines.size() >= 400) break;
            }
            if (lines.size() >= 400) break;
        }
        Set<String> services=new LinkedHashSet<>(), users=new LinkedHashSet<>(), secrets=new LinkedHashSet<>();
        Set<String> domains=new LinkedHashSet<>(), emails=new LinkedHashSet<>();
        int firstCredential=-1;
        for (int i=0;i<lines.size();i++) {
            String line=lines.get(i);
            Matcher labeled=LABEL.matcher(line);
            if (!labeled.matches()) {
                if (EMAIL.matcher(line).matches()) emails.add(line);
                String domain=domain(line);
                if (!domain.isEmpty()) domains.add(domain);
                continue;
            }
            String label=labeled.group(1), value=labeled.group(2).trim();
            boolean isService=SERVICE_LABEL.matcher(label).matches(), isUser=USER_LABEL.matcher(label).matches();
            if (!isService && firstCredential<0) firstCredential=i;
            if (value.isEmpty() && i+1<lines.size()) {
                String following=lines.get(i+1);
                if (!LABEL.matcher(following).matches() && !UI.matcher(following).matches()) {
                    value=following; i++;
                }
            }
            if (value.isEmpty() || UI.matcher(value).matches() || value.length()>512 || HIDDEN.matcher(value).find()
                    || value.matches("[*＊•●·]+") || (value.startsWith("请输入")||value.startsWith("請輸入")) || value.matches("(?i)(please )?enter (your )?.+")) continue;
            if (isService) {
                String domain=domain(value); if(value.length()<=160 || !domain.isEmpty()) services.add(domain.isEmpty()?value:domain);
            } else if (isUser) users.add(value);
            else secrets.add(value);
        }
        String site=only(services);
        if (services.isEmpty()) {
            site=only(domains);
            if (domains.isEmpty() && firstCredential>0) {
                String heading=lines.get(firstCredential-1);
                if (heading.length()<=45 && heading.matches("[\\p{L}][\\p{L}\\p{N} .&_-]*")
                        && !UI.matcher(heading).matches() && !LABEL.matcher(heading).matches()) site=heading;
            }
        }
        return new OcrFields(site,only(users.isEmpty()?emails:users),only(secrets));
    }

    private static String domain(String value) {
        if (!WEB.matcher(value).matches()) return "";
        try {
            String url=value.regionMatches(true,0,"http://",0,7)||value.regionMatches(true,0,"https://",0,8)?value:"https://"+value;
            URI parsed=new URI(url);
            return parsed.getHost()==null?"":parsed.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {return "";}
    }

    private static String only(Set<String> values) {return values.size()==1?values.iterator().next():"";}
}
