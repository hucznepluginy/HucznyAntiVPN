package pl.hukalan.antivpn.universal.cache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import pl.hukalan.antivpn.universal.platform.Scheduler;

public class JsonCacheStore implements CacheStore {

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final File file;
    private final Scheduler scheduler;
    private final LongSupplier ttlMillis;
    private final Consumer<String> warn;
    private final Consumer<String> info;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public JsonCacheStore(File cacheDir, Scheduler scheduler, LongSupplier ttlMillis,
                          Consumer<String> warn, Consumer<String> info) {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
        File old = new File(cacheDir.getParentFile(), "cache.json");
        this.file = new File(cacheDir, "cache.json");
        if (old.exists() && !this.file.exists()) {
            old.renameTo(this.file);
        }
        this.scheduler = scheduler;
        this.ttlMillis = ttlMillis;
        this.warn = warn;
        this.info = info;
    }

    @Override
    public void init() {
        load();
        purgeExpired();
        scheduler.repeatAsync(this::autoSave, 300);
        info.accept("JSON: loaded " + cache.size() + " cache entries.");
    }

    @Override
    public void save(String ip, CacheEntry entry) {
        cache.put(ip, entry);
        dirty.set(true);
    }

    @Override
    public CacheEntry get(String ip) {
        CacheEntry entry = cache.get(ip);
        if (entry == null) return null;
        if (isExpired(entry)) {
            cache.remove(ip);
            dirty.set(true);
            return null;
        }
        return entry;
    }

    @Override
    public boolean remove(String ip) {
        boolean removed = cache.remove(ip) != null;
        if (removed) {
            dirty.set(true);
            scheduler.async(this::forceSave);
        }
        return removed;
    }

    @Override
    public int clear() {
        int count = cache.size();
        cache.clear();
        dirty.set(true);
        forceSave();
        return count;
    }

    @Override
    public List<String> keys() {
        purgeExpired();
        return new ArrayList<>(cache.keySet());
    }

    @Override
    public int size() {
        purgeExpired();
        return cache.size();
    }

    @Override
    public void shutdown() {
        forceSave();
    }

    private void load() {
        if (!file.exists()) return;
        try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            Map<String, CacheEntry> data = gson.fromJson(reader, new TypeToken<Map<String, CacheEntry>>() {}.getType());
            if (data != null) {
                cache.putAll(data);
            }
        } catch (Exception e) {
            warn.accept("Could not load cache.json: " + e.getMessage());
        }
    }

    private boolean isExpired(CacheEntry entry) {
        long maxAge = entry.getTtlMinutes() > 0 ? entry.getTtlMinutes() * 60000L : ttlMillis.getAsLong();
        return (System.currentTimeMillis() - entry.getTime()) > maxAge;
    }

    private boolean purgeExpired() {
        boolean removed = cache.entrySet().removeIf(e -> isExpired(e.getValue()));
        if (removed) {
            dirty.set(true);
        }
        return removed;
    }

    private void autoSave() {
        purgeExpired();
        if (!dirty.get()) return;
        forceSave();
    }

    private synchronized void forceSave() {
        if (!dirty.getAndSet(false)) return;
        File tmp = new File(file.getParentFile(), "cache.json.tmp");
        try {
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                gson.toJson(cache, writer);
            }
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            dirty.set(true);
            warn.accept("Could not save cache.json: " + e.getMessage());
        }
    }
}
