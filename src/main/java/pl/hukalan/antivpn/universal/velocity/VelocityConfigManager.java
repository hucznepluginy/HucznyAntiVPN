package pl.hukalan.antivpn.universal.velocity;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.platform.RuntimeConfig;
import pl.hukalan.antivpn.universal.whitelist.WhitelistAddResult;
import pl.hukalan.antivpn.universal.whitelist.WhitelistEntry;
import pl.hukalan.antivpn.universal.whitelist.WhitelistWriter;

public class VelocityConfigManager implements RuntimeConfig {

    private static final String DEFAULT_PREFIX = "&c&lAntiVPN &8» &7";

    private final VelocityHucznyAntiVPN plugin;
    private final Path dataDirectory;
    private final Logger log;

    private Map<String, Object> configMap = Collections.emptyMap();
    private Map<String, Object> databaseMap = Collections.emptyMap();
    private Map<String, Object> whitelistMap = new LinkedHashMap<>();
    private Map<String, Object> webhooksMap = Collections.emptyMap();
    private Map<String, Object> motdMap = Collections.emptyMap();
    private Map<String, Object> languageMap = Collections.emptyMap();
    private Map<String, Object> fallbackLanguageMap = Collections.emptyMap();

    private String language = LanguageCatalog.DEFAULT;
    private String apiKey;
    private String prefix = DEFAULT_PREFIX;
    private List<String> whitelist = new ArrayList<>();
    private Set<String> whitelistIps = new LinkedHashSet<>();
    private Set<String> whitelistPlayers = new LinkedHashSet<>();
    private boolean legacyWarned;
    private long cacheHours;
    private boolean blockDatacenter;
    private List<String> whitelistAsn = new ArrayList<>();
    private boolean notifyStaff;
    private String storageType;
    private String mysqlHost;
    private int mysqlPort;
    private String mysqlDatabase;
    private String mysqlUser;
    private String mysqlPassword;

    private int apiTimeoutSeconds = 3;
    private int maxConcurrentChecks = 4;
    private boolean failClosed = false;
    private long backoffSeconds = 60;
    private long unknownCacheMinutes = 0;
    private List<String> blockTypes = new ArrayList<>(Arrays.asList("Hosting", "Datacenter", "VPS"));
    private int blockRisk = 0;
    private List<String> blockAsns = new ArrayList<>();

    public VelocityConfigManager(VelocityHucznyAntiVPN plugin, Path dataDirectory, Logger log) {
        this.plugin = plugin;
        this.dataDirectory = dataDirectory;
        this.log = log;
    }

    public void load() {
        Yaml yaml = new Yaml();

        this.configMap = loadMap(yaml, dataDirectory.resolve("config.yml").toFile());
        this.databaseMap = new LinkedHashMap<>(
                loadMap(yaml, dataDirectory.resolve("database.yml").toFile()));
        this.whitelistMap = new LinkedHashMap<>(
                loadMap(yaml, dataDirectory.resolve("whitelist.yml").toFile()));
        this.webhooksMap = loadMap(yaml, dataDirectory.resolve("webhooks.yml").toFile());
        this.motdMap = loadMap(yaml, dataDirectory.resolve("motd.yml").toFile());

        Object languageObj = getNested(configMap, "settings.language", configMap.get("language"));
        this.language = LanguageCatalog.normalizeOrDefault(
                languageObj != null ? languageObj.toString() : null);
        loadLanguageFiles(yaml);

        Object keyObj = getNested(configMap, "settings.api-key", null);
        this.apiKey = keyObj != null ? keyObj.toString() : "YOUR_API_KEY";
        if (isApiKeyMissing(apiKey)) {
            log.warn("========================================");
            log.warn(" WARNING: The API key is not configured!");
            log.warn(" The plugin cannot verify connections.");
            log.warn(" Set it in config.yml (settings.api-key)");
            log.warn(" Register for free at: https://proxycheck.io/");
            log.warn("========================================");
        }

        this.prefix = getRawMessageOrDefault("prefix", DEFAULT_PREFIX);

        this.whitelist = toStringList(whitelistMap.get("whitelist"));
        reindexWhitelist();

        Object chObj = getNested(configMap, "api.keep-cached-for", null);
        this.cacheHours = toHours(chObj, 24L);

        Object bdObj = getNested(configMap, "detection.block-datacenter", null);
        this.blockDatacenter = !(bdObj instanceof Boolean) || (Boolean) bdObj;

        Object nsObj = getNested(configMap, "settings.staff-alerts", null);
        this.notifyStaff = !(nsObj instanceof Boolean) || (Boolean) nsObj;

        Object stObj = getNested(databaseMap, "storage.type", null);
        this.storageType = stObj != null ? stObj.toString().toUpperCase(Locale.ROOT) : "JSON";

        Object mysqlObj = getNested(databaseMap, "storage.mysql", null);
        if (mysqlObj instanceof Map<?, ?>) {
            Map<?, ?> myMap = (Map<?, ?>) mysqlObj;
            Object hostObj = myMap.get("host");
            this.mysqlHost = hostObj != null ? hostObj.toString() : "localhost";
            Object portObj = myMap.get("port");
            this.mysqlPort = portObj instanceof Number ? ((Number) portObj).intValue() : 3306;
            Object dbObj = myMap.get("database");
            this.mysqlDatabase = dbObj != null ? dbObj.toString() : "hucznyantivpn";
            Object userObj = myMap.get("user");
            this.mysqlUser = userObj != null ? userObj.toString() : "root";
            Object passObj = myMap.get("password");
            this.mysqlPassword = passObj != null ? passObj.toString() : "";
        } else {
            this.mysqlHost = "localhost";
            this.mysqlPort = 3306;
            this.mysqlDatabase = "hucznyantivpn";
            this.mysqlUser = "root";
            this.mysqlPassword = "";
        }

        Object timeoutObj = getNested(configMap, "api.timeout-seconds", null);
        this.apiTimeoutSeconds = timeoutObj instanceof Number ? Math.max(1, ((Number) timeoutObj).intValue()) : 3;

        Object concObj = getNested(configMap, "api.max-concurrent-checks", null);
        this.maxConcurrentChecks = concObj instanceof Number ? Math.max(1, ((Number) concObj).intValue()) : 4;

        Object failObj = getNested(configMap, "api.fail-mode", null);
        this.failClosed = failObj != null && "CLOSED".equalsIgnoreCase(failObj.toString());

        Object backoffObj = getNested(configMap, "api.backoff-seconds", null);
        this.backoffSeconds = backoffObj instanceof Number ? Math.max(1, ((Number) backoffObj).longValue()) : 60;

        Object uncacheObj = getNested(configMap, "api.unknown-cache-minutes", null);
        this.unknownCacheMinutes = uncacheObj instanceof Number ? Math.max(0, ((Number) uncacheObj).longValue()) : 0;

        Object btObj = getNested(configMap, "detection.block-types", null);
        if (btObj instanceof List<?>) {
            List<String> types = toStringList(btObj);
            if (!types.isEmpty()) {
                this.blockTypes = types;
            }
        }
        if (containsIgnoreCase(this.blockTypes, "Business")) {
            log.warn("detection.block-types contains \"Business\": ProxyCheck reports most home "
                    + "fibre/cable ISPs as Business, so this blocks regular players. Remove it or use "
                    + "detection.block-asns for one specific provider.");
        }

        Object baObj = getNested(configMap, "detection.block-asns", null);
        if (baObj instanceof List<?>) {
            List<String> asns = toStringList(baObj);
            if (!asns.isEmpty()) {
                this.blockAsns = asns;
            }
        }

        Object riskObj = getNested(configMap, "detection.block-risk", null);
        this.blockRisk = riskObj instanceof Number
                ? Math.max(0, Math.min(100, ((Number) riskObj).intValue())) : 0;

        log.info("Velocity configuration loaded (language: {}).", language);
    }

    /** Loads the selected language file plus the English fallback. */
    private void loadLanguageFiles(Yaml yaml) {
        File folder = dataDirectory.resolve(LanguageCatalog.FOLDER).toFile();
        if (!folder.exists() && !folder.mkdirs()) {
            log.warn("Could not create the lang folder: {}", folder.getAbsolutePath());
        }
        this.languageMap = loadMap(yaml, new File(folder, LanguageCatalog.fileName(language)));
        this.fallbackLanguageMap = loadMap(yaml,
                new File(folder, LanguageCatalog.fileName(LanguageCatalog.DEFAULT)));
    }

    private Map<String, Object> loadMap(Yaml yaml, File file) {
        if (!file.exists()) {
            return Collections.emptyMap();
        }
        try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            Map<String, Object> loaded = yaml.load(reader);
            return loaded != null ? loaded : Collections.emptyMap();
        } catch (Exception e) {
            log.warn("Could not read {}: {}", file.getName(), e.getMessage());
            return Collections.emptyMap();
        }
    }

    private static boolean containsIgnoreCase(List<String> values, String needle) {
        for (String value : values) {
            if (value != null && value.trim().equalsIgnoreCase(needle)) {
                return true;
            }
        }
        return false;
    }

    private List<String> toStringList(Object raw) {
        List<String> values = new ArrayList<>();
        if (raw instanceof List<?>) {
            for (Object item : (List<?>) raw) {
                if (item != null) {
                    values.add(item.toString());
                }
            }
        }
        return values;
    }

    private boolean isApiKeyMissing(String key) {
        if (key == null || key.isEmpty() || key.equals("YOUR_API_KEY") || key.equals("API_KEY")) {
            return true;
        }
        String lower = key.toLowerCase();
        return lower.contains("wklej") || lower.contains("klucz") || lower.contains("paste");
    }

    /** Rebuilds the fast lookup sets after the whitelist file (or its in-memory copy) changed. */
    private void reindexWhitelist() {
        Set<String> ips = new LinkedHashSet<>();
        Set<String> players = new LinkedHashSet<>();
        List<String> asns = new ArrayList<>();
        boolean legacy = false;
        for (String raw : whitelist) {
            legacy |= !WhitelistEntry.isPrefixed(raw);
            WhitelistEntry entry = WhitelistEntry.fromFile(raw);
            if (entry == null) {
                log.warn("Ignoring invalid whitelist entry in whitelist.yml: {}", raw);
                continue;
            }
            switch (entry.getType()) {
                case IP:
                    ips.add(entry.getValue());
                    break;
                case PLAYER:
                    players.add(entry.getValue().toLowerCase(Locale.ROOT));
                    break;
                case ASN:
                default:
                    if (!asns.contains(entry.getValue())) {
                        asns.add(entry.getValue());
                    }
                    break;
            }
        }
        this.whitelistIps = ips;
        this.whitelistPlayers = players;
        this.whitelistAsn = asns;
        if (legacy && !legacyWarned) {
            legacyWarned = true;
            log.warn("whitelist.yml contains entries without a type prefix - they still work, "
                    + "but new entries are saved as ip:<address>, player:<name> or asn:<number>.");
        }
    }

    /** Reads {@code api.keep-cached-for} as a number of hours (numbers and quoted numbers both work). */
    private static long toHours(Object raw, long def) {
        if (raw instanceof Number) {
            return Math.max(0L, ((Number) raw).longValue());
        }
        if (raw != null) {
            try {
                return Math.max(0L, (long) Double.parseDouble(raw.toString().trim()));
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    /** Writes the list back without touching a single comment in whitelist.yml. */
    public synchronized void saveWhitelist() {
        Path file = dataDirectory.resolve("whitelist.yml");
        if (!WhitelistWriter.write(file, whitelist)) {
            log.error("Could not save the whitelist to whitelist.yml!");
            return;
        }
        this.whitelistMap = new LinkedHashMap<>(loadMap(new Yaml(), file.toFile()));
        reindexWhitelist();
    }

    /**
     * Adds an address, a player name or an ASN. The type is detected from the
     * value itself, so {@code 1.2.3.4} is stored as {@code ip:1.2.3.4},
     * {@code Notch} as {@code player:Notch} and {@code AS5617}/{@code as5617}/
     * {@code asn:5617} as {@code asn:AS5617}.
     */
    public synchronized WhitelistAddResult addToWhitelist(String input) {
        WhitelistEntry entry = WhitelistEntry.parseCommandInput(input);
        if (entry == null) {
            return WhitelistAddResult.INVALID;
        }
        for (String existing : whitelist) {
            WhitelistEntry parsed = WhitelistEntry.fromFile(existing);
            if (parsed != null && parsed.getType() == entry.getType()
                    && parsed.getValue().equalsIgnoreCase(entry.getValue())) {
                return WhitelistAddResult.ALREADY_EXISTS;
            }
        }
        whitelist.add(entry.toFileValue());
        if (entry.getType() == WhitelistEntry.Type.IP && plugin.getVpnService() != null) {
            plugin.getVpnService().removeCache(entry.getValue());
        }
        saveWhitelist();
        switch (entry.getType()) {
            case IP:
                return WhitelistAddResult.ADDED_IP;
            case ASN:
                return WhitelistAddResult.ADDED_ASN;
            case PLAYER:
            default:
                return WhitelistAddResult.ADDED_PLAYER;
        }
    }

    /**
     * Removes any whitelist entry: an address, a player name or an ASN. Both the
     * bare value and the prefixed one work ({@code 1.2.3.4}/{@code ip:1.2.3.4},
     * {@code AS5617}/{@code as5617}/{@code asn:AS5617}).
     */
    public synchronized boolean removeFromWhitelist(String input) {
        if (input == null) {
            return false;
        }
        String text = input.trim();
        if (text.isEmpty()) {
            return false;
        }
        WhitelistEntry.Type filter = null;
        String value = text;
        if (text.regionMatches(true, 0, WhitelistEntry.IP_PREFIX, 0, WhitelistEntry.IP_PREFIX.length())) {
            filter = WhitelistEntry.Type.IP;
            value = text.substring(WhitelistEntry.IP_PREFIX.length()).trim();
        } else if (text.regionMatches(true, 0, WhitelistEntry.PLAYER_PREFIX, 0,
                WhitelistEntry.PLAYER_PREFIX.length())) {
            filter = WhitelistEntry.Type.PLAYER;
            value = text.substring(WhitelistEntry.PLAYER_PREFIX.length()).trim();
        } else if (text.regionMatches(true, 0, WhitelistEntry.ASN_PREFIX, 0,
                WhitelistEntry.ASN_PREFIX.length())) {
            filter = WhitelistEntry.Type.ASN;
            value = text.substring(WhitelistEntry.ASN_PREFIX.length()).trim();
        }
        if (filter == WhitelistEntry.Type.ASN) {
            value = normalizeAsn(value);
        }

        List<String> removed = new ArrayList<>();
        for (String raw : whitelist) {
            WhitelistEntry entry = WhitelistEntry.fromFile(raw);
            if (entry == null) {
                if (raw != null && raw.trim().equalsIgnoreCase(text)) {
                    removed.add(raw);
                }
                continue;
            }
            if (filter != null && entry.getType() != filter) {
                continue;
            }
            if (entry.getValue().equalsIgnoreCase(value)) {
                removed.add(raw);
            }
        }
        if (removed.isEmpty()) {
            return false;
        }
        whitelist.removeAll(removed);
        if (filter != WhitelistEntry.Type.PLAYER && filter != WhitelistEntry.Type.ASN
                && plugin.getVpnService() != null) {
            plugin.getVpnService().removeCache(value);
        }
        saveWhitelist();
        return true;
    }

    /** {@code 5617} / {@code as5617} -> {@code AS5617}, so every spelling removes the same ASN. */
    private static String normalizeAsn(String value) {
        String asn = value.trim().toUpperCase(Locale.ROOT);
        if (asn.matches("\\d+") || !asn.startsWith("AS")) {
            asn = "AS" + asn;
        }
        return asn;
    }

    /**
     * Raw text of a language entry: the selected language first, then the
     * default (English) file, then {@code null}.
     */
    public String getRawMessage(String path) {
        String value = lookupMessage(languageMap, path);
        return value != null ? value : lookupMessage(fallbackLanguageMap, path);
    }

    public String getRawMessageOrDefault(String path, String def) {
        String value = getRawMessage(path);
        return value != null ? value : def;
    }

    /**
     * Raw text lines of a language entry that is written as a YAML list (for
     * example the {@code messages.help} screen): the selected language first,
     * then the default (English) file, then an empty list. A plain string entry
     * is returned as a one-element list.
     */
    public List<String> getRawMessageList(String path) {
        List<String> value = lookupMessageList(languageMap, path);
        if (value != null) {
            return value;
        }
        value = lookupMessageList(fallbackLanguageMap, path);
        return value != null ? value : Collections.emptyList();
    }

    private List<String> lookupMessageList(Map<String, Object> map, String path) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        Object current = map;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?>)) {
                return null;
            }
            current = ((Map<?, ?>) current).get(part);
            if (current == null) {
                return null;
            }
        }
        if (current instanceof List<?>) {
            List<String> values = new ArrayList<>();
            for (Object item : (List<?>) current) {
                if (item != null) {
                    values.add(item.toString());
                }
            }
            return values;
        }
        String single = lookupMessage(map, path);
        if (single == null) {
            return null;
        }
        List<String> values = new ArrayList<>();
        values.add(single);
        return values;
    }

    /** Language entry with {@code {PREFIX}} replaced. */
    public String getMessage(String path) {
        return formatMessage(path);
    }

    /** Language entry with placeholders replaced. Colors stay in '&amp;' form. */
    public String formatMessage(String path, String... searchAndReplace) {
        String raw = getRawMessage(path);
        if (raw == null) {
            return "&c[missing language key: " + path + "]";
        }
        return applyPlaceholders(raw, searchAndReplace);
    }

    /** Every line of a list language entry with placeholders replaced. Colors stay in '&amp;' form. */
    public List<String> formatMessageList(String path, String... searchAndReplace) {
        List<String> raw = getRawMessageList(path);
        if (raw.isEmpty()) {
            return Collections.singletonList("&c[missing language key: " + path + "]");
        }
        List<String> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(applyPlaceholders(line, searchAndReplace));
        }
        return result;
    }

    private String applyPlaceholders(String raw, String... searchAndReplace) {
        String msg = raw.replace("{PREFIX}", prefix);
        for (int i = 0; i < searchAndReplace.length - 1; i += 2) {
            String key = searchAndReplace[i];
            String val = searchAndReplace[i + 1];
            if (key != null && val != null) {
                msg = msg.replace(key, val);
            }
        }
        return msg;
    }

    public Component formatComponent(String path, String... searchAndReplace) {
        return toComponent(formatMessage(path, searchAndReplace));
    }

    public Component formatKickComponent(String ip, String country, String asn) {
        return toComponent(formatMessage("messages.kick.denied",
                "{IP}", ip != null ? ip : "Unknown",
                "{COUNTRY}", country != null ? country : "Unknown",
                "{ASN}", asn != null ? asn : "Unknown"));
    }

    public Component formatKickComponentUnverified(String ip) {
        return toComponent(formatMessage("messages.kick.fail-closed",
                "{IP}", ip != null ? ip : "Unknown"));
    }

    public Component formatStaffNotifyComponent(String player, String ip, String country, String asn) {
        return toComponent(formatMessage("messages.staff-notify",
                "{PLAYER}", player != null ? player : "Unknown",
                "{IP}", ip != null ? ip : "Unknown",
                "{COUNTRY}", country != null ? country : "Unknown",
                "{ASN}", asn != null ? asn : "Unknown"));
    }

    public static Component toComponent(String legacyText) {
        if (legacyText == null) {
            return Component.empty();
        }
        return LegacyComponentSerializer.legacyAmpersand().deserialize(legacyText);
    }

    private String lookupMessage(Map<String, Object> map, String path) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        Object current = map;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?>)) {
                return null;
            }
            current = ((Map<?, ?>) current).get(part);
            if (current == null) {
                return null;
            }
        }
        return current.toString();
    }

    private Object getNested(Map<String, Object> map, String path, Object def) {
        if (map == null) {
            return def;
        }
        Object current = map;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?>)) {
                return def;
            }
            current = ((Map<?, ?>) current).get(part);
            if (current == null) {
                return def;
            }
        }
        return current;
    }

    public String getLanguage() {
        return language;
    }

    public String getApiKey() { return apiKey; }
    public String getPrefix() { return prefix; }
    public List<String> getWhitelist() { return whitelist; }
    public Set<String> getWhitelistIps() { return whitelistIps; }
    public Set<String> getWhitelistPlayers() { return whitelistPlayers; }
    public long getCacheHours() { return cacheHours; }
    public boolean isBlockDatacenter() { return blockDatacenter; }
    public List<String> getWhitelistAsn() { return whitelistAsn; }
    public boolean isNotifyStaff() { return notifyStaff; }
    public boolean isWebhooksEnabled() {
        return webhooksMap != null && !Boolean.FALSE.equals(webhooksMap.get("enabled"));
    }
    public String getStorageType() { return storageType; }
    public String getMysqlHost() { return mysqlHost; }
    public int getMysqlPort() { return mysqlPort; }
    public String getMysqlDatabase() { return mysqlDatabase; }
    public String getMysqlUser() { return mysqlUser; }
    public String getMysqlPassword() { return mysqlPassword; }

    public int getApiTimeoutSeconds() { return apiTimeoutSeconds; }
    public int getMaxConcurrentChecks() { return maxConcurrentChecks; }
    public boolean isFailClosed() { return failClosed; }
    public long getBackoffSeconds() { return backoffSeconds; }
    public long getUnknownCacheMinutes() { return unknownCacheMinutes; }
    public List<String> getBlockTypes() { return blockTypes; }
    public int getBlockRisk() { return blockRisk; }
    public List<String> getBlockAsns() { return blockAsns; }
    public Map<String, Object> getWebhooksMap() { return webhooksMap; }

    /** Re-reads only {@code webhooks.yml} (used after {@code /antivpn webhook toggle}). */
    public void reloadWebhooks() {
        this.webhooksMap = loadMap(new Yaml(), dataDirectory.resolve("webhooks.yml").toFile());
    }
    public Map<String, Object> getDatabaseMap() { return databaseMap; }
    public Map<String, Object> getWhitelistMap() { return whitelistMap; }
    public Map<String, Object> getMotdMap() { return motdMap; }
}
