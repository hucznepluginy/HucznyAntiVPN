package pl.hukalan.antivpn.universal.check;

import java.net.InetAddress;

public final class IpValidator {

    private IpValidator() {
    }

    public static boolean isValid(String ip) {
        if (ip == null) return false;
        String s = ip.trim();
        if (s.isEmpty()) return false;
        return s.indexOf(':') >= 0 ? isValidIpv6(s) : isValidIpv4(s);
    }

    public static String normalize(String ip) {
        return ip == null ? null : ip.trim();
    }

    private static boolean isValidIpv4(String s) {
        String[] parts = s.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String p : parts) {
            if (p.isEmpty() || p.length() > 3) return false;
            for (int i = 0; i < p.length(); i++) {
                char c = p.charAt(i);
                if (c < '0' || c > '9') return false;
            }
            int v;
            try {
                v = Integer.parseInt(p);
            } catch (NumberFormatException e) {
                return false;
            }
            if (v < 0 || v > 255) return false;
        }
        return true;
    }

    private static boolean isValidIpv6(String s) {
        if (s.length() < 2) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(c >= '0' && c <= '9') && !(c >= 'a' && c <= 'f') && !(c >= 'A' && c <= 'F')
                    && c != ':' && c != '.') {
                return false;
            }
        }
        // Contains ':' so getByName performs structural parsing without DNS lookup.
        try {
            return InetAddress.getByName(s) instanceof java.net.Inet6Address;
        } catch (Exception e) {
            return false;
        }
    }
}
