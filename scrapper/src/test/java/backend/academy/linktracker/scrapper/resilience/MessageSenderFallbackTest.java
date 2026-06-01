package backend.academy.linktracker.scrapper.resilience;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.kafka.KafkaContainersConfiguration;
import backend.academy.linktracker.scrapper.service.KafkaMessageSender;
import backend.academy.linktracker.scrapper.service.MessageSender;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
        properties = {
            "app.http-client.bot.connect-timeout=300ms",
            "app.http-client.bot.read-timeout=300ms",
            "resilience4j.retry.instances.bot.max-attempts=3",
            "resilience4j.retry.instances.bot.wait-duration=100ms",
            "resilience4j.circuitbreaker.instances.bot.sliding-window-size=10",
            "resilience4j.circuitbreaker.instances.bot.minimum-number-of-calls=10",
            "resilience4j.circuitbreaker.instances.bot.failure-rate-threshold=99"
        })
class MessageSenderFallbackTest extends KafkaContainersConfiguration {

    static WireMockServer wireMock;

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(wireMockConfig().dynamicPort());
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void overrideBot(DynamicPropertyRegistry registry) {
        registry.add("app.bot.base-url", wireMock::baseUrl);
    }

    @Autowired
    MessageSender sender;

    @Autowired
    CircuitBreakerRegistry cbRegistry;

    @MockitoSpyBean
    KafkaMessageSender kafkaSender;

    @BeforeEach
    void resetState() {
        wireMock.resetAll();
        CircuitBreaker cb = cbRegistry.circuitBreaker("bot");
        cb.reset();
        cb.transitionToClosedState();
    }

    @Test
    void httpFailure_triggersKafkaFallback() {
        wireMock.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(500)));
        LinkUpdate update = new LinkUpdate(1L, URI.create("https://github.com/o/r"), "description", List.of(42L));

        sender.send(update);

        wireMock.verify(3, postRequestedFor(anyUrl()));
        verify(kafkaSender, times(1)).send(any(LinkUpdate.class));
    }
}
