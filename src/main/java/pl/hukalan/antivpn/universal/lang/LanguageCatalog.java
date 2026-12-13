package pl.hukalan.antivpn.universal.lang;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Registry of the languages shipped inside the plugin JAR.
 *
 * <p>Every language is a plain YAML file kept in the {@code lang} folder of the
 * plugin data directory ({@code lang/en.yml}, {@code lang/pl.yml}). Shipping a
 * new translation means dropping a new file next to the existing ones and
 * registering its code here.</p>
 */
public final class LanguageCatalog {

    /** Folder (inside the plugin data directory) holding the language files. */
    public static final String FOLDER = "lang";

    /** Language used when the configured one is missing or unsupported. */
    public static final String DEFAULT = "en";

    private static final Map<String, String> LANGUAGES;

    static {
        Map<String, String> languages = new LinkedHashMap<>();
        languages.put("en", "English");
        languages.put("pl", "Polski");
        LANGUAGES = Collections.unmodifiableMap(languages);
    }

    private LanguageCatalog() {
    }

    /** Supported language codes in presentation order. */
    public static List<String> codes() {
        return List.copyOf(LANGUAGES.keySet());
    }

    public static boolean isSupported(String code) {
        return resolve(code) != null;
    }

    /** Returns the canonical code (lower case) or {@code null} when unsupported. */
    public static String resolve(String code) {
        String normalized = normalizeCode(code);
        return LANGUAGES.containsKey(normalized) ? normalized : null;
    }

    /** Returns the canonical code or the default one for blank/unsupported input. */
    public static String normalizeOrDefault(String code) {
        String resolved = resolve(code);
        return resolved != null ? resolved : DEFAULT;
    }

    /** Human readable name, e.g. {@code English} or {@code Polski}. */
    public static String displayName(String code) {
        String resolved = normalizeOrDefault(code);
        String name = LANGUAGES.get(resolved);
        return name != null ? name : resolved;
    }

    /** File name inside the {@code lang} folder, e.g. {@code en.yml}. */
    public static String fileName(String code) {
        return normalizeOrDefault(code) + ".yml";
    }

    /** Classpath resource path, e.g. {@code lang/en.yml}. */
    public static String resourcePath(String code) {
        return FOLDER + "/" + fileName(code);
    }

    private static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }
}
