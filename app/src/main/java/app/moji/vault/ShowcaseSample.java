package app.moji.vault;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/** Fixed reference data for the visual sample; never persisted or mixed with user records. */
final class ShowcaseSample {
    static final int YEAR=2026,MONTH=12,TODAY=4;
    static final class Item {
        final int day,cents;
        final String name,brand,foreign,account;
        final boolean paid,active;
        Item(int day,String name,String brand,int cents,String foreign,String account,boolean paid,boolean active){
            this.day=day;this.name=name;this.brand=brand;this.cents=cents;this.foreign=foreign;
            this.account=account;this.paid=paid;this.active=active;
        }
    }
    private static Item item(int day,String name,String brand,int cents,String foreign,String account,boolean paid){
        return new Item(day,name,brand,cents,foreign,account,paid,true);
    }
    static final List<Item> ITEMS=List.of(
        item(1,"中国电信宽带卡","telecom",10200,"","中国区",true),
        item(1,"云服务示例","waves",21735,"","中国区",true),
        item(1,"应用服务示例","appstore",20000,"","中国区",true),
        item(1,"存储空间示例","icloud",20000,"","中国区",true),
        new Item(1,"已停用示例","waves",0,"","中国区",false,false),
        item(4,"X 订阅 · @turingou","x",254,"₺19.40","土耳其区",false),
        item(6,"YouTube Premium","youtube",6800,"","美国区",false),
        item(6,"视频服务示例","youtube",10000,"","美国区",false),
        item(10,"Claude Max 5x","claude",83431,"$124.99","美国区",false),
        item(10,"开发工具示例","github",9800,"","美国区",false),
        item(20,"U 服务","u",8800,"","美国区",false),
        item(20,"影音服务示例","u",7200,"","美国区",false),
        item(22,"Google Gemini","gemini",15000,"","美国区",false),
        item(22,"AI 工具示例","gemini",12800,"","美国区",false),
        item(23,"应用服务","fire",3000,"","美国区",false),
        item(24,"Cloudflare","cloudflare",4000,"","美国区",false),
        item(24,"网络服务示例","cloudflare",15000,"","美国区",false),
        item(25,"iCloud+","icloud",2100,"","美国区",false),
        item(25,"家庭云空间示例","icloud",9278,"","美国区",false),
        item(28,"Spotify","spotify",3500,"","美国区",false),
        item(29,"GitHub","github",2800,"","美国区",false)
    );
    private ShowcaseSample(){}
    static int activeCount(){int n=0;for(Item x:ITEMS)if(x.active)n++;return n;}
    static int total(){int sum=0;for(Item x:ITEMS)if(x.active)sum+=x.cents;return sum;}
    static int paid(){int sum=0;for(Item x:ITEMS)if(x.active&&x.paid)sum+=x.cents;return sum;}
    static int pending(){return total()-paid();}
    static String amount(int cents){
        NumberFormat f=NumberFormat.getNumberInstance(Locale.CHINA);f.setMinimumFractionDigits(2);f.setMaximumFractionDigits(2);
        return "¥"+f.format(cents/100.0);
    }
}
