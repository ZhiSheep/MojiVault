package app.moji.vault;

import java.net.IDN;
import java.net.URI;
import java.util.Locale;

/** Accept only web addresses with an explicit, unambiguous host and no embedded credentials. */
final class WebAddress {
    private WebAddress() {}

    static String input(String text) {
        if (text == null) return null;
        String raw = text.trim();
        if (raw.isEmpty() || raw.startsWith("//")) return null;
        if (!raw.contains("://")) {
            if (raw.matches("(?i)^[a-z][a-z0-9+.-]*:.*")
                    && !raw.matches("^[^:/?#]+:[0-9]+(?:[/?#].*)?$")) return null;
            raw = "https://" + raw;
        }
        return absolute(raw);
    }

    static String absolute(String value) {
        if (value == null || value.isEmpty() || value.length() > 8192 || value.indexOf('\\') >= 0) return null;
        try {
            URI parsed = new URI(value);
            String scheme = parsed.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return null;
            scheme = scheme.toLowerCase(Locale.ROOT);
            String authority = parsed.getRawAuthority();
            if (authority == null || authority.contains("@") || authority.contains("%")) return null;
            String name = authority;
            String portText = "";
            int split = name.lastIndexOf(':');
            if (split >= 0 && split > name.lastIndexOf(']')) {
                portText = name.substring(split + 1);
                name = name.substring(0,split);
                if (!portText.matches("[0-9]{1,5}")) return null;
                int port = Integer.parseInt(portText);
                if (port <= 0 || port > 65535) return null;
                portText = (port == 443 && scheme.equals("https") || port == 80 && scheme.equals("http"))
                        ? "" : ":" + port;
            }
            if (name.isEmpty()) return null;
            if (!name.startsWith("[")) name = IDN.toASCII(name,IDN.USE_STD3_ASCII_RULES);
            name = name.toLowerCase(Locale.ROOT);
            String path = parsed.getRawPath();
            String address = scheme + "://" + name + portText + (path == null || path.isEmpty() ? "/" : path);
            if (parsed.getRawQuery() != null) address += "?" + parsed.getRawQuery();
            if (parsed.getRawFragment() != null) address += "#" + parsed.getRawFragment();
            URI safe = new URI(address);
            if (safe.getHost() == null || safe.getRawUserInfo() != null) return null;
            return safe.toASCIIString();
        } catch (Exception invalid) {
            return null;
        }
    }

    static String origin(String normalized) {
        return URI.create(normalized).getRawAuthority();
    }
}
