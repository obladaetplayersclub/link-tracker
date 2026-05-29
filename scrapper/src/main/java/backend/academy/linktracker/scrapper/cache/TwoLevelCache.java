package backend.academy.linktracker.scrapper.cache;

import java.util.concurrent.Callable;
import org.springframework.cache.Cache;
import org.springframework.lang.Nullable;

public class TwoLevelCache implements Cache {

    private final String name;
    private final Cache localCache;
    private final Cache remoteCache;

    public TwoLevelCache(String name, Cache localCache, Cache remoteCache) {
        this.name = name;
        this.localCache = localCache;
        this.remoteCache = remoteCache;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Object getNativeCache() {
        return this;
    }

    @Override
    @Nullable
    public ValueWrapper get(Object key) {
        ValueWrapper local = localCache.get(key);
        if (local != null) {
            return local;
        }
        ValueWrapper remote = remoteCache.get(key);
        if (remote != null) {
            localCache.put(key, remote.get());
        }
        return remote;
    }

    @Override
    @Nullable
    public <T> T get(Object key, @Nullable Class<T> type) {
        ValueWrapper localWrapper = localCache.get(key);
        if (localWrapper != null) {
            return type != null ? type.cast(localWrapper.get()) : (T) localWrapper.get();
        }
        T remote = remoteCache.get(key, type);
        if (remote != null) {
            localCache.put(key, remote);
        }
        return remote;
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        ValueWrapper localWrapper = localCache.get(key);
        if (localWrapper != null) {
            return (T) localWrapper.get();
        }
        T loaded = remoteCache.get(key, valueLoader);
        if (loaded != null) {
            localCache.put(key, loaded);
        }
        return loaded;
    }

    @Override
    public void put(Object key, @Nullable Object value) {
        remoteCache.put(key, value);
        localCache.put(key, value);
    }

    @Override
    @Nullable
    public ValueWrapper putIfAbsent(Object key, @Nullable Object value) {
        ValueWrapper existing = remoteCache.putIfAbsent(key, value);
        if (existing == null) {
            localCache.put(key, value);
        }
        return existing;
    }

    @Override
    public void evict(Object key) {
        remoteCache.evict(key);
        localCache.evict(key);
    }

    @Override
    public void clear() {
        remoteCache.clear();
        localCache.clear();
    }

    public Cache getLocalCache() {
        return localCache;
    }
}
