package pl.hukalan.antivpn.universal.whitelist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites only the {@code whitelist:} list of {@code whitelist.yml}.
 *
 * <p>The file is edited as plain text on purpose: a YAML dump would drop every
 * comment (including the inline notes like {@code # Orange Polska}), reorder the
 * entries and change the quoting style. Here the header comments, the comments
 * between entries and the existing lines are kept byte for byte - only removed
 * entries disappear and new ones are appended to the list.</p>
 */
public final class WhitelistWriter {

    /** Root key holding the list. */
    public static final String KEY = "whitelist";

    private static final Pattern KEY_LINE = Pattern.compile("^" + KEY + "[ \\t]*:(.*)$");
    private static final Pattern ITEM_LINE = Pattern.compile("^([ \\t]*)-[ \\t]*(.*)$");

    private WhitelistWriter() {
    }

    /** Renders the new file content; the input string is not modified. */
    public static String render(String content, List<String> entries) {
        List<String> values = new ArrayList<>();
        if (entries != null) {
            for (String entry : entries) {
                if (entry != null && !entry.trim().isEmpty()) {
                    values.add(entry.trim());
                }
            }
        }

        String text = content == null ? "" : content;
        String eol = text.contains("\r\n") ? "\r\n" : "\n";
        boolean trailingNewline = text.endsWith("\n");
        List<String> lines = new ArrayList<>();
        if (!text.isEmpty()) {
            for (String line : text.split("\n", -1)) {
                lines.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
            }
            if (trailingNewline) {
                lines.remove(lines.size() - 1);
            }
        }

        int keyIndex = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (KEY_LINE.matcher(lines.get(i)).matches()) {
                keyIndex = i;
                break;
            }
        }

        List<String> result;
        if (keyIndex < 0) {
            result = new ArrayList<>(lines);
            if (!result.isEmpty() && !result.get(result.size() - 1).trim().isEmpty()) {
                result.add("");
            }
            result.add(KEY + ":");
            for (String value : values) {
                result.add("  - \"" + value + "\"");
            }
        } else {
            result = renderExistingBlock(lines, keyIndex, values);
        }

        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < result.size(); i++) {
            builder.append(result.get(i));
            if (i < result.size() - 1) {
                builder.append(eol);
            }
        }
        if (trailingNewline && builder.length() > 0) {
            builder.append(eol);
        }
        return builder.toString();
    }

    /** Rewrites the existing {@code whitelist:} block, keeping its comments and entries. */
    private static List<String> renderExistingBlock(List<String> lines, int keyIndex, List<String> values) {
        List<String> result = new ArrayList<>(lines.subList(0, keyIndex + 1));
        String remainder = KEY_LINE.matcher(lines.get(keyIndex)).replaceFirst("$1");
        if (!remainder.trim().isEmpty()) {
            // e.g. "whitelist: []" - the inline value is replaced by the block below
            result.set(keyIndex, KEY + ":");
        }

        String indent = "  ";
        boolean indentTaken = false;
        Set<String> kept = new HashSet<>();
        List<String> block = new ArrayList<>();
        int i = keyIndex + 1;
        while (i < lines.size()) {
            String line = lines.get(i);
            String trimmed = line.trim();
            Matcher item = ITEM_LINE.matcher(line);
            boolean isItem = item.matches();
            if (!isItem && !trimmed.isEmpty() && !trimmed.startsWith("#")) {
                break; // next root key - the list block ends here
            }
            if (isItem) {
                if (!indentTaken) {
                    indent = item.group(1);
                    indentTaken = true;
                }
                String normalized = normalize(unquote(item.group(2)));
                if (containsNormalized(values, normalized) && kept.add(normalized)) {
                    block.add(line);
                }
            } else {
                block.add(line);
            }
            i++;
        }

        // Blank lines that close the block stay below the entries, so new ones are
        // appended directly to the list instead of after the separating blank line.
        int tail = block.size();
        while (tail > 0 && block.get(tail - 1).trim().isEmpty()) {
            tail--;
        }
        result.addAll(block.subList(0, tail));
        for (String value : values) {
            if (kept.add(normalize(value))) {
                result.add(indent + "- \"" + value + "\"");
            }
        }
        result.addAll(block.subList(tail, block.size()));
        result.addAll(lines.subList(i, lines.size()));
        return result;
    }

    /**
     * Writes the list back to disk. The file is replaced atomically when the
     * filesystem supports it, so an interrupted save can never truncate it.
     *
     * @return {@code true} when the file is up to date afterwards
     */
    public static boolean write(Path file, List<String> entries) {
        if (file == null) {
            return false;
        }
        try {
            Path absolute = file.toAbsolutePath();
            String content = Files.isRegularFile(absolute)
                    ? Files.readString(absolute, StandardCharsets.UTF_8) : "";
            String updated = render(content, entries);
            if (updated.equals(content)) {
                return true;
            }
            Path parent = absolute.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = Files.createTempFile(parent, "whitelist", ".yml.tmp");
            Files.writeString(temp, updated, StandardCharsets.UTF_8);
            try {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean containsNormalized(List<String> values, String normalized) {
        for (String value : values) {
            if (normalize(value).equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    /** Removes a trailing inline comment and the surrounding quotes. */
    private static String unquote(String raw) {
        String withoutComment = stripComment(raw).trim();
        if (withoutComment.length() >= 2) {
            char first = withoutComment.charAt(0);
            char last = withoutComment.charAt(withoutComment.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return withoutComment.substring(1, withoutComment.length() - 1).trim();
            }
        }
        return withoutComment;
    }

    /** Cuts everything from the first {@code #} that is not inside quotes. */
    private static String stripComment(String raw) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '#' && !inDouble && !inSingle) {
                return raw.substring(0, i);
            }
        }
        return raw;
    }
}
