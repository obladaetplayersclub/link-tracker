package backend.academy.linktracker.scrapper.configuration;

import backend.academy.linktracker.scrapper.cache.TwoLevelCacheManager;
import backend.academy.linktracker.scrapper.properties.CacheProperties;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

@Configuration
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
@ConditionalOnProperty(name = "app.cache.type", havingValue = "VALKEY")
@RequiredArgsConstructor
public class ValkeyCacheConfig {

    public static final String LIST_LINKS_CACHE = "list-links";

    private final CacheProperties cacheProperties;

    @Bean
    public RedisCacheManager redisCacheManager(RedisConnectionFactory connectionFactory) {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY);
        mapper.activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType(Object.class)
                        .build(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(cacheProperties.getListLinksTtl())
                        .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                                new GenericJackson2JsonRedisSerializer(mapper))))
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.cache.client-side-caching", havingValue = "true")
    public CaffeineCacheManager localCacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(cacheProperties.getLocalCacheMaxSize())
                .expireAfterWrite(cacheProperties.getListLinksTtl()));
        return manager;
    }

    @Bean
    @Primary
    public CacheManager cacheManager(
            RedisCacheManager redisCacheManager,
            org.springframework.beans.factory.ObjectProvider<CaffeineCacheManager> localCacheManagerProvider) {
        CaffeineCacheManager localCacheManager = localCacheManagerProvider.getIfAvailable();
        if (localCacheManager != null) {
            return new TwoLevelCacheManager(localCacheManager, redisCacheManager);
        }
        return redisCacheManager;
    }
}
