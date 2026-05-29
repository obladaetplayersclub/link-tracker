package backend.academy.linktracker.scrapper.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import backend.academy.linktracker.scrapper.configuration.ValkeyCacheConfig;
import backend.academy.linktracker.scrapper.domain.Link;
import backend.academy.linktracker.scrapper.parser.LinkParser;
import backend.academy.linktracker.scrapper.repository.ComponentTest;
import backend.academy.linktracker.scrapper.service.LinkService;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@TestPropertySource(
        properties = {
            "app.database-access-type=SQL",
            "app.cache.type=VALKEY",
            "app.cache.list-links-ttl=10s",
            "app.cache.client-side-caching=true",
            "app.cache.local-cache-max-size=100"
        })
public class LinkServiceCacheTest extends ComponentTest {

    @SuppressWarnings("resource")
    static final GenericContainer<?> VALKEY = new GenericContainer<>(
                    DockerImageName.parse("bitnamilegacy/valkey:8.1.3-debian-12-r3"))
            .withEnv("ALLOW_EMPTY_PASSWORD", "yes")
            .withExposedPorts(6379);

    static {
        VALKEY.start();
    }

    @DynamicPropertySource
    static void valkeyProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", VALKEY::getHost);
        registry.add("spring.data.redis.port", () -> VALKEY.getMappedPort(6379));
    }

    @Autowired
    LinkService linkService;

    @Autowired
    CacheManager cacheManager;

    @Autowired
    List<LinkParser> parsers;

    @BeforeEach
    void clearCache() {
        Cache cache = cacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        if (cache != null) {
            cache.clear();
        }
    }

    @Test
    void findAllByChatId_shouldPopulateCacheOnFirstCall() {
        long chatId = 100L;
        URI url = URI.create("https://github.com/owner/repo");
        seedChatWithLink(chatId, url);

        Cache cache = cacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        assertThat(cache).isNotNull();
        assertThat(cache.get(chatId)).isNull();

        List<Link> result = linkService.findAllByChatId(chatId);
        assertThat(result).hasSize(1);

        Cache.ValueWrapper cached = cache.get(chatId);
        assertThat(cached).as("cache should be populated after read").isNotNull();
    }

    @Test
    void add_shouldEvictCacheForChat() {
        long chatId = 101L;
        URI url = URI.create("https://github.com/owner/repo");
        seedChatWithLink(chatId, url);
        linkService.findAllByChatId(chatId);

        Cache cache = cacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        assertThat(cache).isNotNull();
        assertThat(cache.get(chatId)).as("primed cache").isNotNull();

        linkService.add(chatId, URI.create("https://github.com/owner/another"), List.of());

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> assertThat(cache.get(chatId))
                .as("cache must be evicted after add")
                .isNull());
    }

    @Test
    void remove_shouldEvictCacheForChat() {
        long chatId = 102L;
        URI url = URI.create("https://github.com/owner/repo");
        seedChatWithLink(chatId, url);
        linkService.findAllByChatId(chatId);

        Cache cache = cacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        assertThat(cache).isNotNull();
        assertThat(cache.get(chatId)).isNotNull();

        linkService.remove(chatId, url);

        await().atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> assertThat(cache.get(chatId)).isNull());
    }

    @Test
    void cache_shouldExpireAfterTtl() {
        long chatId = 103L;
        URI url = URI.create("https://github.com/owner/repo");
        seedChatWithLink(chatId, url);
        linkService.findAllByChatId(chatId);

        Cache cache = cacheManager.getCache(ValkeyCacheConfig.LIST_LINKS_CACHE);
        assertThat(cache).isNotNull();
        assertThat(cache.get(chatId)).isNotNull();

        await().atMost(Duration.ofSeconds(15))
                .pollInterval(Duration.ofSeconds(1))
                .untilAsserted(() -> assertThat(cache.get(chatId))
                        .as("ttl=10s, entry must be evicted")
                        .isNull());
    }

    private void seedChatWithLink(long chatId, URI url) {
        jdbcTemplate.update("INSERT INTO chats (chat_id) VALUES (?)", chatId);
        jdbcTemplate.update("INSERT INTO links (url, last_updated) VALUES (?, now())", url.toString());
        jdbcTemplate.update(
                "INSERT INTO chat_links (chat_id, link_id) "
                        + "VALUES ((SELECT id FROM chats WHERE chat_id = ?), (SELECT id FROM links WHERE url = ?))",
                chatId,
                url.toString());
    }
}
