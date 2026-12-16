package pl.hukalan.antivpn.universal.paper;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.platform.RuntimeConfig;
import pl.hukalan.antivpn.universal.whitelist.WhitelistAddResult;
import pl.hukalan.antivpn.universal.whitelist.WhitelistEntry;
import pl.hukalan.antivpn.universal.whitelist.WhitelistWriter;

public class PaperConfigManager implements RuntimeConfig {

    private static final String DEFAULT_PREFIX = "&c&lAntiVPN &8» &7";

    private final HucznyAntiVPN plugin;

    private String apiKey;
    private String prefix = "";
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
    private List<String> blockTypes = Arrays.asList("Hosting", "Datacenter", "VPS");
    private int blockRisk = 0;
    private List<String> blockAsns = new ArrayList<>();

    public PaperConfigManager(HucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();
        Logger log = plugin.getLogger();

        this.apiKey = config.getString("settings.api-key", "YOUR_API_KEY");
        if (isApiKeyMissing(apiKey)) {
            log.warning("========================================");
            log.warning(" WARNING: The API key is not configured!");
            log.warning(" The plugin cannot verify connections.");
            log.warning(" Set it in config.yml (settings.api-key)");
            log.warning(" Register for free at: https://proxycheck.io/");
            log.warning("========================================");
        }

        this.prefix = colorize(getRawMessageOrDefault("prefix", DEFAULT_PREFIX));

        FileConfiguration wlCfg = plugin.getWhitelistConfig();
        this.whitelist = wlCfg != null && wlCfg.isList("whitelist")
                ? new ArrayList<>(wlCfg.getStringList("whitelist"))
                : new ArrayList<>();
        reindexWhitelist();

        this.cacheHours = toHours(config.get("api.keep-cached-for"), 24L);
        this.blockDatacenter = config.getBoolean("detection.block-datacenter", true);
        this.notifyStaff = config.getBoolean("settings.staff-alerts", true);

        FileConfiguration storage = plugin.getDatabaseConfig();
        this.storageType = storage != null
                ? storage.getString("storage.type", "JSON").toUpperCase(Locale.ROOT)
                : "JSON";
        this.mysqlHost = storage != null ? storage.getString("storage.mysql.host", "localhost") : "localhost";
        this.mysqlPort = storage != null ? storage.getInt("storage.mysql.port", 3306) : 3306;
        this.mysqlDatabase = storage != null
                ? storage.getString("storage.mysql.database", "hucznyantivpn") : "hucznyantivpn";
        this.mysqlUser = storage != null ? storage.getString("storage.mysql.user", "root") : "root";
        this.mysqlPassword = storage != null ? storage.getString("storage.mysql.password", "") : "";

        Object timeoutObj = config.get("api.timeout-seconds");
        this.apiTimeoutSeconds = timeoutObj instanceof Number ? Math.max(1, ((Number) timeoutObj).intValue()) : 3;

        Object concObj = config.get("api.max-concurrent-checks");
        this.maxConcurrentChecks = concObj instanceof Number ? Math.max(1, ((Number) concObj).intValue()) : 4;

        Object failObj = config.get("api.fail-mode");
        this.failClosed = failObj != null && "CLOSED".equalsIgnoreCase(failObj.toString());

        Object backoffObj = config.get("api.backoff-seconds");
        this.backoffSeconds = backoffObj instanceof Number ? Math.max(1, ((Number) backoffObj).longValue()) : 60;

        Object uncacheObj = config.get("api.unknown-cache-minutes");
        this.unknownCacheMinutes = uncacheObj instanceof Number ? Math.max(0, ((Number) uncacheObj).longValue()) : 0;

        List<String> types = config.getStringList("detection.block-types");
        if (!types.isEmpty()) {
            this.blockTypes = new ArrayList<>(types);
        }
        if (containsIgnoreCase(this.blockTypes, "Business")) {
            log.warning("detection.block-types contains \"Business\": ProxyCheck reports most home "
                    + "fibre/cable ISPs as Business, so this blocks regular players. Remove it or use "
                    + "detection.block-asns for one specific provider.");
        }

        List<String> asns = config.getStringList("detection.block-asns");
        if (!asns.isEmpty()) {
            this.blockAsns = new ArrayList<>(asns);
        }

        Object riskObj = config.get("detection.block-risk");
        this.blockRisk = riskObj instanceof Number
                ? Math.max(0, Math.min(100, ((Number) riskObj).intValue())) : 0;

        log.info("Paper configuration loaded (language: " + getLanguage() + ").");
    }

    private static boolean containsIgnoreCase(List<String> values, String needle) {
        for (String value : values) {
            if (value != null && value.trim().equalsIgnoreCase(needle)) {
                return true;
            }
        }
        return false;
    }

    private boolean isApiKeyMissing(String key) {
        if (key == null || key.isEmpty() || key.equals("YOUR_API_KEY") || key.equals("API_KEY")) {
            return true;
        }
        String lower = key.toLowerCase();
        return lower.contains("wklej") || lower.contains("klucz") || lower.contains("paste");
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
                plugin.getLogger().warning("Ignoring invalid whitelist entry in whitelist.yml: " + raw);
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
            plugin.getLogger().warning("whitelist.yml contains entries without a type prefix - they still work, "
                    + "but new entries are saved as ip:<address>, player:<name> or asn:<number>.");
        }
    }

    /** Writes the list back without touching a single comment in whitelist.yml. */
    public void saveWhitelist() {
        File file = new File(plugin.getDataFolder(), "whitelist.yml");
        if (!WhitelistWriter.write(file.toPath(), whitelist)) {
            plugin.getLogger().warning("Could not save whitelist.yml.");
            return;
        }
        plugin.loadWhitelistFile();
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
        if (asn.matches("\\d+")) {
            asn = "AS" + asn;
        } else if (!asn.startsWith("AS")) {
            asn = "AS" + asn;
        }
        return asn;
    }

    /**
     * Raw text of a language entry: the selected language first, then the
     * default (English) file, then {@code null}.
     */
    public String getRawMessage(String path) {
        FileConfiguration selected = plugin.getLanguageConfig();
        String value = selected != null ? selected.getString(path) : null;
        if (value != null) {
            return value;
        }
        FileConfiguration fallback = plugin.getFallbackLanguageConfig();
        return fallback != null ? fallback.getString(path) : null;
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
        List<String> value = readMessageList(plugin.getLanguageConfig(), path);
        if (value != null) {
            return value;
        }
        value = readMessageList(plugin.getFallbackLanguageConfig(), path);
        return value != null ? value : Collections.emptyList();
    }

    private static List<String> readMessageList(FileConfiguration config, String path) {
        if (config == null) {
            return null;
        }
        if (config.isList(path)) {
            return new ArrayList<>(config.getStringList(path));
        }
        String single = config.getString(path);
        if (single == null) {
            return null;
        }
        List<String> list = new ArrayList<>();
        list.add(single);
        return list;
    }

    /** Language entry with {@code {PREFIX}} replaced and colors translated. */
    public String getMessage(String path) {
        return formatMessage(path);
    }

    /** Language entry with placeholders replaced and colors translated. */
    public String formatMessage(String path, String... searchAndReplace) {
        String raw = getRawMessage(path);
        if (raw == null) {
            return colorize("&c[missing language key: " + path + "]");
        }
        return colorize(applyPlaceholders(raw, searchAndReplace));
    }

    /** Every line of a list language entry with placeholders replaced and colors translated. */
    public List<String> formatMessageList(String path, String... searchAndReplace) {
        List<String> raw = getRawMessageList(path);
        if (raw.isEmpty()) {
            return Collections.singletonList(colorize("&c[missing language key: " + path + "]"));
        }
        List<String> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(colorize(applyPlaceholders(line, searchAndReplace)));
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

    public String formatKickMessage(String ip, String country, String asn) {
        return formatMessage("messages.kick.denied",
                "{IP}", ip != null ? ip : "Unknown",
                "{COUNTRY}", country != null ? country : "Unknown",
                "{ASN}", asn != null ? asn : "Unknown");
    }

    public String formatKickMessageUnverified(String ip) {
        return formatMessage("messages.kick.fail-closed",
                "{IP}", ip != null ? ip : "Unknown");
    }

    public String formatStaffNotifyMessage(String player, String ip, String country, String asn) {
        return formatMessage("messages.staff-notify",
                "{PLAYER}", player != null ? player : "Unknown",
                "{IP}", ip != null ? ip : "Unknown",
                "{COUNTRY}", country != null ? country : "Unknown",
                "{ASN}", asn != null ? asn : "Unknown");
    }

    public String colorize(String text) {
        if (text == null) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public String getLanguage() {
        return LanguageCatalog.normalizeOrDefault(plugin.getLanguage());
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
        return plugin.getWebhooks() != null && plugin.getWebhooks().getBoolean("enabled", true);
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
}
