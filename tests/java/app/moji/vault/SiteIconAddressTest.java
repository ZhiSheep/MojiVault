package app.moji.vault;

import java.net.InetAddress;

public final class SiteIconAddressTest {
    private static void test(String address,boolean expected)throws Exception{
        boolean actual=SiteIconAddress.isPublic(InetAddress.getByName(address));
        if(actual!=expected)throw new AssertionError(address+" expected "+expected+" got "+actual);
    }
    public static void main(String[] args)throws Exception{
        for(String address:new String[]{"8.8.8.8","1.1.1.1","2606:4700:4700::1111","2001:4860:4860::8888"})test(address,true);
        for(String address:new String[]{"0.0.0.0","127.0.0.1","10.1.2.3","172.16.0.1","192.168.0.1","100.64.0.1","169.254.1.1",
                "192.0.0.1","192.0.2.1","198.18.0.1","198.51.100.1","203.0.113.1","224.0.0.1","255.255.255.255",
                "::1","fe80::1","fc00::1","2001:db8::1","2002:7f00:1::1","::ffff:127.0.0.1"})test(address,false);
        System.out.println("Website icon public-address filtering: PASS");
    }
}
