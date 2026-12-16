package pl.hukalan.antivpn.universal.check;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import pl.hukalan.antivpn.universal.api.ApiResult;
import pl.hukalan.antivpn.universal.api.ProxyCheckApi;
import pl.hukalan.antivpn.universal.cache.CacheEntry;
import pl.hukalan.antivpn.universal.cache.CacheStore;
import pl.hukalan.antivpn.universal.platform.RuntimeConfig;

public class CheckEngine {

    private static final String USER_AGENT = "HucznyAntiVPN/2.0";

    private final RuntimeConfig config;
    private volatile CacheStore store;
    private final Consumer<String> warn;
    private final Consumer<String> error;
    private final Consumer<String> info;

    private final AtomicInteger totalChecks = new AtomicInteger();
    private final AtomicInteger totalBlocks = new AtomicInteger();
    private final AtomicInteger apiErrors = new AtomicInteger();
    private final AtomicInteger cacheHits = new AtomicInteger();
    private final AtomicLong blockedUntil = new AtomicLong(0);
    private final AtomicLong lastErrorAt = new AtomicLong(0);
    private final AtomicReference<String> lastApiStatus = new AtomicReference<>("-");

    private final Semaphore concurrency;
    private final Map<String, CompletableFuture<VPNResult>> inFlight = new ConcurrentHashMap<>();

    public CheckEngine(RuntimeConfig config, CacheStore store,
                       Consumer<String> warn, Consumer<String> error, Consumer<String> info) {
        this.config = config;
        this.store = store;
        this.warn = warn;
        this.error = error;
        this.info = info;
        this.concurrency = new Semaphore(Math.max(1, config.getMaxConcurrentChecks()));
    }

    public boolean isWhitelisted(String ip, String name) {
        if (ip != null) {
            String t = ip.trim();
            if (t.equals("127.0.0.1") || t.equals("0:0:0:0:0:0:0:1") || t.equals("::1") || t.equalsIgnoreCase("localhost")) {
                return true;
            }
            Set<String> ips = config.getWhitelistIps();
            if (ips != null) {
                for (String entry : ips) {
                    if (entry != null && entry.equalsIgnoreCase(t)) {
                        return true;
                    }
                }
            }
        }
        if (name != null) {
            Set<String> players = config.getWhitelistPlayers();
            if (players != null && players.contains(name.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public VPNResult resolve(String rawIp, String name) {
        String ip = IpValidator.normalize(rawIp);
        if (ip == null || ip.isEmpty()) return VPNResult.allow();
        if (isWhitelisted(ip, name)) return VPNResult.allow();
        if (!IpValidator.isValid(ip)) return VPNResult.allow();

        CacheEntry cached = store.get(ip);
        if (cached != null) {
            cacheHits.incrementAndGet();
            return new VPNResult(cached.isVpn(), cached.getAsn(), cached.getCountry());
        }

        if (System.currentTimeMillis() < blockedUntil.get()) {
            return VPNResult.unknown();
        }

        CompletableFuture<VPNResult> existing = inFlight.get(ip);
        if (existing != null) {
            return await(existing);
        }
        CompletableFuture<VPNResult> future = new CompletableFuture<>();
        CompletableFuture<VPNResult> raced = inFlight.putIfAbsent(ip, future);
        if (raced != null) {
            return await(raced);
        }
        try {
            VPNResult result = queryOnce(ip);
            future.complete(result);
            return result;
        } finally {
            inFlight.remove(ip);
        }
    }

    public VPNResult check(String rawIp) {
        String ip = IpValidator.normalize(rawIp);
        if (ip == null || !IpValidator.isValid(ip)) return VPNResult.unknown();
        if (System.currentTimeMillis() < blockedUntil.get()) {
            return VPNResult.unknown();
        }
        CompletableFuture<VPNResult> existing = inFlight.get(ip);
        if (existing != null) {
            return await(existing);
        }
        return queryOnce(ip);
    }

    private VPNResult await(CompletableFuture<VPNResult> future) {
        try {
            return future.get(Math.max(1, config.getApiTimeoutSeconds() + 2), TimeUnit.SECONDS);
        } catch (Exception e) {
            return VPNResult.unknown();
        }
    }

    private VPNResult queryOnce(String ip) {
        boolean acquired = false;
        try {
            acquired = concurrency.tryAcquire(config.getApiTimeoutSeconds() + 2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return VPNResult.unknown();
        }
        if (!acquired) {
            warn.accept("Concurrent check limit reached — skipping " + ip + ".");
            return VPNResult.unknown();
        }
        try {
            totalChecks.incrementAndGet();
            ApiResult r = ProxyCheckApi.query(ip, config.getApiKey(), config.getApiTimeoutSeconds(), USER_AGENT);
            lastApiStatus.set(r.getStatus().name());

            switch (r.getStatus()) {
                case OK: {
                    DetectionSettings ds = new DetectionSettings(config.isBlockDatacenter(),
                            toSet(config.getBlockTypes()), toSet(config.getWhitelistAsn()), config.getBlockRisk(),
                            toSet(config.getBlockAsns()));
                    boolean blocked = ds.shouldBlock(r);
                    if (blocked) totalBlocks.incrementAndGet();
                    store.save(ip, CacheEntry.create(blocked, r.getAsn(), r.getCountry(), config.getCacheHours() * 3600000L));
                    return new VPNResult(blocked, r.getAsn(), r.getCountry());
                }
                case WARNING:
                case DENY: {
                    scheduleBackoff();
                    logRateLimited("ProxyCheck " + r.getStatus().name() + " (limit zapytan): " + r.getMessage());
                    cacheUnknownIfConfigured(ip);
                    return VPNResult.unknown();
                }
                case ERROR:
                case INVALID:
                default: {
                    apiErrors.incrementAndGet();
                    logRateLimited("ProxyCheck error: " + r.getMessage());
                    cacheUnknownIfConfigured(ip);
                    return VPNResult.unknown();
                }
            }
        } catch (Exception e) {
            apiErrors.incrementAndGet();
            lastApiStatus.set("EXCEPTION");
            logRateLimited("Error while checking IP " + ip + ": " + e.getMessage());
            cacheUnknownIfConfigured(ip);
            return VPNResult.unknown();
        } finally {
            concurrency.release();
        }
    }

    private void cacheUnknownIfConfigured(String ip) {
        long minutes = config.getUnknownCacheMinutes();
        if (minutes > 0) {
            store.save(ip, CacheEntry.create(false, "?", "?", minutes * 60000L));
        }
    }

    private void scheduleBackoff() {
        blockedUntil.set(System.currentTimeMillis() + Math.max(1, config.getBackoffSeconds()) * 1000L);
    }

    private void logRateLimited(String message) {
        long now = System.currentTimeMillis();
        if (now - lastErrorAt.get() >= 60000L) {
            lastErrorAt.set(now);
            error.accept(message);
        }
    }

    private Set<String> toSet(java.util.List<String> list) {
        Set<String> set = new HashSet<>();
        if (list != null) {
            for (String s : list) {
                if (s != null) set.add(s.trim().toLowerCase(Locale.ROOT));
            }
        }
        return set;
    }

    public int getCacheSize() { return store.size(); }
    public int getTotalChecks() { return totalChecks.get(); }
    public int getTotalBlocks() { return totalBlocks.get(); }
    public int getApiErrors() { return apiErrors.get(); }
    public int getCacheHits() { return cacheHits.get(); }
    public String getLastApiStatus() { return lastApiStatus.get(); }
    public int getInFlightCount() { return inFlight.size(); }

    public CacheEntry getCacheEntry(String ip) {
        return ip == null ? null : store.get(IpValidator.normalize(ip));
    }

    public boolean removeCache(String ip) {
        return ip != null && store.remove(IpValidator.normalize(ip));
    }

    public int clearAllCache() {
        return store.clear();
    }

    public java.util.List<String> getCachedIps() {
        return store.keys();
    }

    public void shutdown() {
        store.shutdown();
    }

    public void swapStore(CacheStore newStore) {
        this.store = newStore;
    }
}
