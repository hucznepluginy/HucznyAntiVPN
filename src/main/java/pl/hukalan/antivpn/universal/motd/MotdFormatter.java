package pl.hukalan.antivpn.universal.motd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts the text of {@code motd.yml} into the legacy section format
 * ({@code §}) understood by both the Paper and the Velocity server list ping.
 *
 * <p>Supported syntax: {@code &a} codes, {@code &#RRGGBB} hex colours and the
 * {@code <center>} tag, which is removed and replaced by leading spaces computed
 * from the (approximate) Minecraft font width.</p>
 */
public final class MotdFormatter {

    private static final String CENTER_TAG = "<center>";
    private static final String SECTION = "\u00a7";
    /** Width of a MOTD line in the client (320 px). */
    private static final int LINE_WIDTH = 320;
    private static final String CODES = "0123456789abcdefklmnorABCDEFKLMNOR";
    private static final Pattern HEX_COLOR = Pattern.compile("&#([0-9a-fA-F]{6})");

    private MotdFormatter() {
    }

    /** Colours and centres every line, then joins them with a newline. */
    public static String render(String... lines) {
        List<String> rendered = new ArrayList<>();
        if (lines != null) {
            for (String line : lines) {
                if (line != null) {
                    rendered.add(formatLine(line));
                }
            }
        }
        return String.join("\n", rendered);
    }

    /** Colours one line and applies {@code <center>} when present. */
    public static String formatLine(String raw) {
        String text = raw == null ? "" : raw;
        boolean center = text.toLowerCase(Locale.ROOT).contains(CENTER_TAG);
        if (center) {
            text = text.replaceAll("(?i)" + Pattern.quote(CENTER_TAG), "");
        }
        String colored = colorize(text);
        return center ? center(colored) : colored;
    }

    /** Replaces {@code &#RRGGBB} and {@code &x} codes with {@code §} codes. */
    public static String colorize(String text) {
        if (text == null) {
            return "";
        }
        Matcher matcher = HEX_COLOR.matcher(text);
        StringBuilder hexed = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder(SECTION).append('x');
            for (char c : hex.toCharArray()) {
                replacement.append(SECTION).append(c);
            }
            matcher.appendReplacement(hexed, Matcher.quoteReplacement(replacement.toString()));
        }
        matcher.appendTail(hexed);
        return translateAmpersands(hexed.toString());
    }

    /** Pads the line with spaces so it looks centred in the server list. */
    public static String center(String colored) {
        int width = 0;
        for (char c : stripCodes(colored).toCharArray()) {
            width += charWidth(c);
        }
        int spaces = Math.max(0, (LINE_WIDTH - width) / 2) / 4;
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < spaces; i++) {
            builder.append(' ');
        }
        return builder.append(colored).toString();
    }

    /** Text without the {@code §} colour codes - used for measuring. */
    public static String stripCodes(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                i++;
                continue;
            }
            builder.append(c);
        }
        return builder.toString();
    }

    private static String translateAmpersands(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length() && CODES.indexOf(text.charAt(i + 1)) >= 0) {
                builder.append(SECTION).append(Character.toLowerCase(text.charAt(i + 1)));
                i++;
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /** Rough width of a glyph of the default Minecraft font. */
    private static int charWidth(char c) {
        switch (c) {
            case ' ':
                return 4;
            case '!':
            case ',':
            case '.':
            case ':':
            case ';':
            case 'i':
            case '|':
            case '\'':
                return 2;
            case '"':
            case '(':
            case ')':
            case '*':
            case 'I':
            case '[':
            case ']':
            case 't':
            case '{':
            case '}':
                return 4;
            case '<':
            case '>':
            case 'f':
            case 'k':
            case 'l':
                return 5;
            case '@':
                return 7;
            default:
                return 6;
        }
    }
}
