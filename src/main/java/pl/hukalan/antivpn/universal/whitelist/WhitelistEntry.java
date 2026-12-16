package pl.hukalan.antivpn.universal.whitelist;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import pl.hukalan.antivpn.universal.check.IpValidator;

/**
 * One line of the {@code whitelist} list in {@code whitelist.yml}.
 *
 * <p>Entries are stored with an explicit type prefix ({@code ip:}, {@code player:},
 * {@code asn:}) so a player called like an address can never be confused with it.
 * Files written by older versions contain bare values; those are auto-detected so
 * nobody silently loses their whitelist after an update.</p>
 */
public final class WhitelistEntry {

    /** Entry kinds understood by the plugin. */
    public enum Type {
        IP,
        PLAYER,
        ASN
    }

    public static final String IP_PREFIX = "ip:";
    public static final String PLAYER_PREFIX = "player:";
    public static final String ASN_PREFIX = "asn:";

    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern ASN_NAME = Pattern.compile("(?i)AS\\d{1,10}");

    private final Type type;
    private final String value;

    private WhitelistEntry(Type type, String value) {
        this.type = type;
        this.value = value;
    }

    public Type getType() {
        return type;
    }

    public String getValue() {
        return value;
    }

    public boolean isAsn() {
        return type == Type.ASN;
    }

    /** Value exactly as it should be stored in {@code whitelist.yml}. */
    public String toFileValue() {
        return prefix(type) + value;
    }

    /**
     * Parses a line of {@code whitelist.yml}.
     *
     * @return the entry, or {@code null} when the line is not a valid entry
     */
    public static WhitelistEntry fromFile(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (startsWithIgnoreCase(text, IP_PREFIX)) {
            return ip(text.substring(IP_PREFIX.length()));
        }
        if (startsWithIgnoreCase(text, PLAYER_PREFIX)) {
            return player(text.substring(PLAYER_PREFIX.length()));
        }
        if (startsWithIgnoreCase(text, ASN_PREFIX)) {
            return asn(text.substring(ASN_PREFIX.length()));
        }
        // Legacy (unprefixed) entry - detect the type from the value itself.
        if (IpValidator.isValid(text)) {
            return new WhitelistEntry(Type.IP, text);
        }
        if (PLAYER_NAME.matcher(text).matches()) {
            return new WhitelistEntry(Type.PLAYER, text);
        }
        return null;
    }

    /**
     * Parses player input of {@code /antivpn whitelist add/remove}. The prefix is
     * optional ({@code ip:}, {@code player:}, {@code asn:} or nothing at all) and so
     * is the {@code AS} part of an ASN: {@code AS5617}, {@code as5617},
     * {@code asn:5617} and {@code asn:AS5617} all mean the same network operator.
     *
     * <p>Digits alone ({@code 12345}) stay a player name - an ASN has to be given
     * either with the {@code asn:} prefix or with the {@code AS} prefix.</p>
     *
     * @return the entry, or {@code null} when the input is invalid
     */
    public static WhitelistEntry parseCommandInput(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (looksLikeAsn(text)) {
            return asn(text);
        }
        return fromFile(text);
    }

    /** {@code false} for entries written by old versions (no {@code ip:}/{@code player:}/{@code asn:} prefix). */
    public static boolean isPrefixed(String raw) {
        if (raw == null) {
            return false;
        }
        String text = raw.trim();
        return startsWithIgnoreCase(text, IP_PREFIX) || startsWithIgnoreCase(text, PLAYER_PREFIX)
                || startsWithIgnoreCase(text, ASN_PREFIX);
    }

    /** {@code true} for {@code asn:...} and bare {@code AS12345} values. */
    public static boolean looksLikeAsn(String raw) {
        if (raw == null) {
            return false;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return false;
        }
        return startsWithIgnoreCase(text, ASN_PREFIX) || ASN_NAME.matcher(text).matches();
    }

    /** Bare values ({@code type:} stripped) of every entry: IPs, player names and ASNs. */
    public static List<String> values(List<String> rawEntries) {
        List<String> values = new ArrayList<>();
        if (rawEntries == null) {
            return values;
        }
        for (String raw : rawEntries) {
            WhitelistEntry entry = fromFile(raw);
            if (entry != null) {
                values.add(entry.getValue());
            }
        }
        return values;
    }

    private static WhitelistEntry ip(String rawValue) {
        String value = rawValue.trim();
        return IpValidator.isValid(value) ? new WhitelistEntry(Type.IP, value) : null;
    }

    private static WhitelistEntry player(String rawValue) {
        String value = rawValue.trim();
        return PLAYER_NAME.matcher(value).matches() ? new WhitelistEntry(Type.PLAYER, value) : null;
    }

    private static WhitelistEntry asn(String rawValue) {
        String value = rawValue.trim();
        if (startsWithIgnoreCase(value, ASN_PREFIX)) {
            value = value.substring(ASN_PREFIX.length()).trim();
        }
        value = value.toUpperCase(Locale.ROOT);
        if (value.matches("\\d+")) {
            value = "AS" + value;
        }
        return ASN_NAME.matcher(value).matches() ? new WhitelistEntry(Type.ASN, value) : null;
    }

    private static String prefix(Type type) {
        switch (type) {
            case IP:
                return IP_PREFIX;
            case PLAYER:
                return PLAYER_PREFIX;
            case ASN:
            default:
                return ASN_PREFIX;
        }
    }

    private static boolean startsWithIgnoreCase(String text, String prefix) {
        return text.regionMatches(true, 0, prefix, 0, prefix.length());
    }
}
