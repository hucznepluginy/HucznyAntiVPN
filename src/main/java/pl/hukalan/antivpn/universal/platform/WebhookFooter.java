package pl.hukalan.antivpn.universal.platform;

import java.util.Map;

/**
 * Footer of a Discord embed as configured in {@code webhooks.yml}.
 *
 * <p>The shipped file uses {@code content}, {@code icon}, {@code enabled} and
 * {@code timestamp}; older files used {@code text}/{@code message} and an
 * {@code icon-url}, so both spellings are still read. Discord draws the
 * embed timestamp inside the footer row, therefore a disabled footer drops the
 * timestamp as well - otherwise the message would end with a lonely date.</p>
 *
 * @param text      footer text (trimmed, may be empty)
 * @param icon      footer icon URL (trimmed, empty when disabled/not set)
 * @param enabled   {@code footer.enabled}
 * @param timestamp {@code footer.timestamp} (falls back to the embed level)
 */
public record WebhookFooter(String text, String icon, boolean enabled, boolean timestamp) {

    private static final String[] TEXT_KEYS = {"content", "text", "message"};
    private static final String[] ICON_KEYS = {"icon", "icon-url", "icon_url", "footer-icon", "footer-icon-url"};

    /**
     * Reads a {@code footer} block.
     *
     * @param section          the footer section, or {@code null} when the file has none
     * @param fallbackIcon     icon used when the footer does not name one
     * @param defaultTimestamp value of {@code footer.timestamp} when the key is missing
     */
    public static WebhookFooter parse(Map<?, ?> section, String fallbackIcon, boolean defaultTimestamp) {
        if (section == null) {
            return new WebhookFooter("", clean(fallbackIcon), false, false);
        }

        boolean enabled = readFlag(section.get("enabled"), true);
        boolean timestamp = section.containsKey("timestamp")
                ? readFlag(section.get("timestamp"), defaultTimestamp)
                : defaultTimestamp;

        String text = "";
        for (String key : TEXT_KEYS) {
            if (section.containsKey(key)) {
                Object value = section.get(key);
                text = value == null ? "" : value.toString().trim();
                break;
            }
        }
        if (text.equalsIgnoreCase("none") || text.equalsIgnoreCase("false")) {
            text = "";
        }

        String icon = fallbackIcon;
        for (String key : ICON_KEYS) {
            if (section.containsKey(key)) {
                Object value = section.get(key);
                icon = value == null ? "" : value.toString();
                break;
            }
        }

        return new WebhookFooter(text, clean(icon), enabled, timestamp);
    }

    /** {@code true} when a footer object has to be sent (switched on and with visible text). */
    public boolean hasText() {
        return enabled && !text.isEmpty();
    }

    /** {@code true} when the embed timestamp has to be sent - only next to an enabled footer. */
    public boolean sendsTimestamp() {
        return enabled && timestamp;
    }

    public boolean hasIcon() {
        return !icon.isEmpty();
    }

    /** Reads {@code true}/{@code yes}/{@code now}/{@code on} and {@code false}/{@code no}/{@code none}/{@code off}. */
    public static boolean readFlag(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String text = value.toString().trim();
        if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("yes")
                || text.equalsIgnoreCase("now") || text.equalsIgnoreCase("on")) {
            return true;
        }
        if (text.equalsIgnoreCase("false") || text.equalsIgnoreCase("no")
                || text.equalsIgnoreCase("none") || text.equalsIgnoreCase("off")) {
            return false;
        }
        return fallback;
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty() || value.equalsIgnoreCase("none") || value.equalsIgnoreCase("false")) {
            return "";
        }
        return value;
    }
}
