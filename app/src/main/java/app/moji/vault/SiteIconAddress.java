package app.moji.vault;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

/** Reject special-use addresses before an icon request is allowed to connect. */
final class SiteIconAddress {
    private SiteIconAddress() {}
    static boolean isPublic(InetAddress address) {
        if(address==null||address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()
                ||address.isSiteLocalAddress()||address.isMulticastAddress())return false;
        byte[] b=address.getAddress();
        if(address instanceof Inet4Address){
            int a=b[0]&255,c=b[1]&255,d=b[2]&255;
            if(a==0||a==10||a==127||a>=224||a==100&&(c>=64&&c<=127)||a==169&&c==254
                    ||a==172&&(c>=16&&c<=31)||a==192&&c==168||a==192&&c==0&&(d==0||d==2)
                    ||a==192&&c==88&&d==99||a==198&&(c==18||c==19)||a==198&&c==51&&d==100
                    ||a==203&&c==0&&d==113)return false;
            return true;
        }
        if(address instanceof Inet6Address){
            int a=b[0]&255,c=b[1]&255;
            // Permit only globally routed unicast; exclude documentation and IPv4 transition tunnels.
            if((a&0xe0)!=0x20||a==0x20&&c==0x02)return false;
            if(a==0x20&&c==0x01&&((b[2]&255)==0x0d&&(b[3]&255)==0xb8||(b[2]&255)==0&&(b[3]&255)==0))return false;
            return true;
        }
        return false;
    }
}
