package backend.academy.linktracker.scrapper.cache;

import backend.academy.linktracker.scrapper.configuration.ValkeyCacheConfig;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.TrackingArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.protocol.ProtocolVersion;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.cache.Cache;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(name = "app.cache.client-side-caching", havingValue = "true")
@RequiredArgsConstructor
public class ClientSideCacheInvalidator {

    private static final String KEY_PREFIX = ValkeyCacheConfig.LIST_LINKS_CACHE + "::";

    private final DataRedisProperties redisProperties;
    private final CaffeineCacheManager localCacheManager;

    private RedisClient client;
    private StatefulRedisConnection<String, String> connection;

    @PostConstruct
    public void init() {
        RedisURI uri = RedisURI.builder()
                .withHost(redisProperties.getHost())
                .withPort(redisProperties.getPort())
                .build();

        client = RedisClient.create(uri);
        client.setOptions(
                ClientOptions.builder().protocolVersion(ProtocolVersion.RESP3).build());

        connection = client.connect();
        connection.addListener(this::onPushMessage);
        connection.sync().clientTracking(TrackingArgs.Builder.enabled().bcast().prefixes(KEY_PREFIX));

        log.atInfo().log("Client-side caching enabled, CLIENT TRACKING active with prefix {}", KEY_PREFIX);
    }

    @PreDestroy
    public void destroy() {
        if (connection != null) {
            connection.close();
        }
        if (client != null) {
            client.shutdown();
        }
    }

    private void onPushMessage(PushMessage message) {
        if (!"invalidate".equals(message.getType())) {
            return;
        }
        Cache cache = localCacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        if (cache == null) {
            return;
        }
        List<Object> content = message.getContent();
        if (content.isEmpty()) {
            return;
        }
        Object payload = content.get(0);
        if (payload instanceof List<?> keys) {
            for (Object rawKey : keys) {
                String keyStr = decode(rawKey);
                if (keyStr != null && keyStr.startsWith(KEY_PREFIX)) {
                    String actualKey = keyStr.substring(KEY_PREFIX.length());
                    cache.evict(actualKey);
                    log.atDebug().log("Evicted key {} from local cache by Valkey invalidation", actualKey);
                }
            }
        }
    }

    private String decode(Object raw) {
        if (raw instanceof ByteBuffer buffer) {
            byte[] bytes = new byte[buffer.remaining()];
            buffer.duplicate().get(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (raw instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return raw == null ? null : raw.toString();
    }
}
