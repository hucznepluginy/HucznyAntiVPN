package pl.hukalan.antivpn.universal.lang;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Updates the {@code settings.language} entry of {@code config.yml} in place.
 *
 * <p>The file is edited as plain text on purpose: dumping the YAML again would
 * strip every comment written by the plugin author. Only the indented
 * {@code language:} line is rewritten, so the rest of the configuration stays
 * byte for byte identical.</p>
 */
public final class LanguageConfigUpdater {

    private static final Pattern LANGUAGE_KEY =
            Pattern.compile("(?m)^([ \\t]*)language[ \\t]*:([^\\r\\n#]*)");
    private static final Pattern SETTINGS_KEY =
            Pattern.compile("(?m)^settings[ \\t]*:([^\\r\\n#]*)");

    private LanguageConfigUpdater() {
    }

    /**
     * Reads the language stored in the given configuration file.
     *
     * @return canonical code, or {@code null} when the file or key is missing
     */
    public static String read(Path configFile) {
        if (configFile == null || !Files.isRegularFile(configFile)) {
            return null;
        }
        try {
            return readFromContent(Files.readString(configFile, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        }
    }

    /** Pure helper used by {@link #read(Path)}. */
    public static String readFromContent(String content) {
        if (content == null) {
            return null;
        }
        Matcher matcher = LANGUAGE_KEY.matcher(content);
        String indented = null;
        String root = null;
        while (matcher.find()) {
            String candidate = unquote(matcher.group(2));
            if (matcher.group(1).isEmpty()) {
                if (root == null) {
                    root = candidate;
                }
            } else if (indented == null) {
                indented = candidate;
            }
        }
        String raw = indented != null ? indented : root;
        return raw != null ? LanguageCatalog.resolve(raw) : null;
    }

    private static String unquote(String raw) {
        return raw == null ? "" : raw.replace("\"", "").replace("'", "").trim();
    }

    /**
     * Persists the language choice in the given configuration file.
     *
     * @return {@code true} when the file exists and was written successfully
     */
    public static boolean write(Path configFile, String languageCode) {
        if (configFile == null || !Files.isRegularFile(configFile)) {
            return false;
        }
        String code = LanguageCatalog.normalizeOrDefault(languageCode);
        try {
            String content = Files.readString(configFile, StandardCharsets.UTF_8);
            String updated = replaceLanguageLine(content, code);
            if (!updated.equals(content)) {
                Files.writeString(configFile, updated, StandardCharsets.UTF_8);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Pure text transformation used by {@link #write(Path, String)}.
     *
     * <p>The existing {@code language:} line keeps its indentation; when the key
     * is missing it is added to the {@code settings} section, and if even that
     * does not exist a short comment block with the available codes is appended.</p>
     */
    public static String replaceLanguageLine(String content, String languageCode) {
        String code = LanguageCatalog.normalizeOrDefault(languageCode);
        String text = content == null ? "" : content;
        String quoted = "language: \"" + code + "\"";

        Matcher matcher = LANGUAGE_KEY.matcher(text);
        String indent = null;
        int start = -1;
        int end = -1;
        while (matcher.find()) {
            if (!matcher.group(1).isEmpty()) {
                indent = matcher.group(1);
                start = matcher.start();
                end = matcher.end();
                break;
            }
            if (start < 0) {
                indent = "";
                start = matcher.start();
                end = matcher.end();
            }
        }
        if (start >= 0) {
            return text.substring(0, start) + indent + quoted + text.substring(end);
        }

        Matcher settings = SETTINGS_KEY.matcher(text);
        if (settings.find() && settings.group(1).trim().isEmpty()) {
            String eol = text.contains("\r\n") ? "\r\n" : "\n";
            int insertAt = settings.end();
            return text.substring(0, insertAt) + eol + "  " + quoted + text.substring(insertAt);
        }

        StringBuilder builder = new StringBuilder(text);
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
            builder.append('\n');
        }
        builder.append('\n');
        builder.append("# Language of every plugin message. Available: ")
                .append(String.join(", ", LanguageCatalog.codes())).append('\n');
        builder.append("# Translations live in the ").append(LanguageCatalog.FOLDER).append(" folder.\n");
        builder.append(quoted).append('\n');
        return builder.toString();
    }
}
