package backend.academy.linktracker.scrapper.cache;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.lang.Nullable;

public class TwoLevelCacheManager implements CacheManager {

    private final CacheManager localCacheManager;
    private final CacheManager remoteCacheManager;
    private final ConcurrentMap<String, Cache> caches = new ConcurrentHashMap<>();

    public TwoLevelCacheManager(CacheManager localCacheManager, CacheManager remoteCacheManager) {
        this.localCacheManager = localCacheManager;
        this.remoteCacheManager = remoteCacheManager;
    }

    @Override
    @Nullable
    public Cache getCache(String name) {
        return caches.computeIfAbsent(name, this::compose);
    }

    @Override
    public Collection<String> getCacheNames() {
        return remoteCacheManager.getCacheNames();
    }

    @Nullable
    private Cache compose(String name) {
        Cache local = localCacheManager.getCache(name);
        Cache remote = remoteCacheManager.getCache(name);
        if (local == null || remote == null) {
            return null;
        }
        return new TwoLevelCache(name, local, remote);
    }
}
