package pl.hukalan.antivpn.universal.cache;

import java.util.List;

public interface CacheStore {

    void init();

    void save(String ip, CacheEntry entry);

    CacheEntry get(String ip);

    boolean remove(String ip);

    int clear();

    List<String> keys();

    int size();

    void shutdown();
}
