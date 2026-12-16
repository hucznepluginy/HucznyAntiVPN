package pl.hukalan.antivpn.universal.platform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Updates the root {@code enabled} switch of {@code webhooks.yml} in place.
 *
 * <p>Mirrors {@code LanguageConfigUpdater}: the file is edited as plain text on
 * purpose, so every comment and every nested {@code enabled} (the per-event and
 * embed ones) stays byte for byte identical. Only a root level {@code enabled:}
 * line - the one starting in the first column - is rewritten; the indented
 * {@code events.<name>.enabled} lines are never touched.</p>
 */
public final class WebhooksConfigUpdater {

    private static final Pattern ROOT_ENABLED_KEY =
            Pattern.compile("(?m)^enabled[ \\t]*:([^\\r\\n#]*)");

    private WebhooksConfigUpdater() {
    }

    /**
     * Reads the webhook switch stored in the given file.
     *
     * @return {@code TRUE}/{@code FALSE}, or {@code null} when the file or the key is missing
     */
    public static Boolean read(Path webhooksFile) {
        if (webhooksFile == null || !Files.isRegularFile(webhooksFile)) {
            return null;
        }
        try {
            return readFromContent(Files.readString(webhooksFile, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        }
    }

    /** Pure helper used by {@link #read(Path)}. */
    public static Boolean readFromContent(String content) {
        if (content == null) {
            return null;
        }
        Matcher matcher = ROOT_ENABLED_KEY.matcher(content);
        if (!matcher.find()) {
            return null;
        }
        String value = matcher.group(1).replace("\"", "").replace("'", "").trim();
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        return null;
    }

    /**
     * Persists the webhook switch in the given file.
     *
     * @return {@code true} when the file exists and was written successfully
     */
    public static boolean write(Path webhooksFile, boolean enabled) {
        if (webhooksFile == null || !Files.isRegularFile(webhooksFile)) {
            return false;
        }
        try {
            String content = Files.readString(webhooksFile, StandardCharsets.UTF_8);
            String updated = replaceEnabledLine(content, enabled);
            if (!updated.equals(content)) {
                Files.writeString(webhooksFile, updated, StandardCharsets.UTF_8);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Pure text transformation used by {@link #write(Path, boolean)}.
     *
     * <p>The existing root {@code enabled:} line keeps its inline comment; when the
     * key is missing a short block with the switch is appended at the end.</p>
     */
    public static String replaceEnabledLine(String content, boolean enabled) {
        String text = content == null ? "" : content;
        String replacement = "enabled: " + enabled;
        Matcher matcher = ROOT_ENABLED_KEY.matcher(text);
        if (matcher.find()) {
            return text.substring(0, matcher.start()) + replacement + text.substring(matcher.end());
        }

        StringBuilder builder = new StringBuilder(text);
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
            builder.append('\n');
        }
        builder.append('\n');
        builder.append("# Should Discord notifications be sent at all\n");
        builder.append(replacement).append('\n');
        return builder.toString();
    }
}
