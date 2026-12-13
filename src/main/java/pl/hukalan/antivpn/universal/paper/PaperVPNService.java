package pl.hukalan.antivpn.universal.paper;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.cache.CacheEntry;
import pl.hukalan.antivpn.universal.cache.CacheStore;
import pl.hukalan.antivpn.universal.cache.JsonCacheStore;
import pl.hukalan.antivpn.universal.cache.MysqlCacheStore;
import pl.hukalan.antivpn.universal.cache.MysqlSettings;
import pl.hukalan.antivpn.universal.check.CheckEngine;
import pl.hukalan.antivpn.universal.check.VPNResult;

public class PaperVPNService {

    private final HucznyAntiVPN plugin;
    private final PaperConfigManager config;
    private final PaperScheduler scheduler;
    private final Consumer<String> warn;
    private final Consumer<String> error;
    private final Consumer<String> info;

    private volatile CacheStore store;
    private volatile CheckEngine engine;

    public PaperVPNService(HucznyAntiVPN plugin) {
        this.plugin = plugin;
        this.config = plugin.getConfigManager();
        this.scheduler = plugin.getTaskScheduler();
        this.warn = plugin.getLogger()::warning;
        this.error = plugin.getLogger()::severe;
        this.info = plugin.getLogger()::info;
        this.setup();
    }

    private void setup() {
        this.store = createStore();
        this.engine = new CheckEngine(config, store, warn, error, info);
    }

    private CacheStore createStore() {
        if ("MYSQL".equalsIgnoreCase(config.getStorageType())) {
            try {
                MysqlSettings settings = new MysqlSettings(
                        config.getMysqlHost(), config.getMysqlPort(), config.getMysqlDatabase(),
                        config.getMysqlUser(), config.getMysqlPassword());
                MysqlCacheStore mysql = new MysqlCacheStore(settings, scheduler, () -> config.getCacheHours() * 3600000L, warn, info);
                mysql.init();
                return mysql;
            } catch (Exception e) {
                error.accept(e.getMessage() != null && !e.getMessage().isBlank()
                        ? e.getMessage()
                        : "Could not connect to MySQL: " + MysqlCacheStore.rootMessage(e));
                warn.accept("Falling back to the JSON cache for this session. Fix storage.mysql in database.yml "
                        + "(host, port, existing database, user, password) and run /antivpn reload to retry MySQL.");
            }
        }
        JsonCacheStore json = new JsonCacheStore(new File(plugin.getDataFolder(), "cache"),
                scheduler, () -> config.getCacheHours() * 3600000L, warn, info);
        json.init();
        return json;
    }

    /** Storage backend that is actually in use: {@code MYSQL} or {@code JSON}. */
    public String getStorageType() {
        return store instanceof MysqlCacheStore ? "MYSQL" : "JSON";
    }

    /** Storage shown in {@code /antivpn status}; flags the JSON fallback after a MySQL failure. */
    public String getStorageLabel() {
        if (store instanceof MysqlCacheStore) {
            return "MYSQL";
        }
        return "MYSQL".equalsIgnoreCase(config.getStorageType()) ? "JSON (MySQL unavailable)" : "JSON";
    }

    public boolean isWhitelisted(String ip, String name) {
        return engine.isWhitelisted(ip, name);
    }

    public boolean hasValidCache(String ip) {
        return engine.getCacheEntry(ip) != null;
    }

    public VPNResult getFromCache(String ip) {
        CacheEntry entry = engine.getCacheEntry(ip);
        if (entry == null) return null;
        return new VPNResult(entry.isVpn(), entry.getAsn(), entry.getCountry());
    }

    public CacheEntry getCacheEntry(String ip) {
        return engine.getCacheEntry(ip);
    }

    public VPNResult check(String ip) {
        return engine.check(ip);
    }

    public VPNResult resolve(String ip, String name) {
        return engine.resolve(ip, name);
    }

    public boolean removeCache(String ip) {
        return engine.removeCache(ip);
    }

    public int clearAllCache() {
        return engine.clearAllCache();
    }

    public List<String> getCachedIps() {
        return engine.getCachedIps();
    }

    public int getCacheSize() { return engine.getCacheSize(); }
    public int getTotalChecks() { return engine.getTotalChecks(); }
    public int getTotalBlocks() { return engine.getTotalBlocks(); }
    public int getApiErrors() { return engine.getApiErrors(); }
    public int getCacheHits() { return engine.getCacheHits(); }
    public String getLastApiStatus() { return engine.getLastApiStatus(); }
    public int getInFlightCount() { return engine.getInFlightCount(); }

    public synchronized void reload() {
        CacheStore old = store;
        if (old != null) {
            old.shutdown();
        }
        CacheStore fresh = createStore();
        engine.swapStore(fresh);
        this.store = fresh;
    }

    public void shutdown() {
        if (store != null) {
            store.shutdown();
        }
    }
}
