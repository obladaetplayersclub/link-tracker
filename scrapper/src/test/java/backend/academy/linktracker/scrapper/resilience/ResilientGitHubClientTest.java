package backend.academy.linktracker.scrapper.resilience;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import backend.academy.linktracker.scrapper.kafka.KafkaContainersConfiguration;
import backend.academy.linktracker.scrapper.service.resilience.ResilientGitHubClient;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestPropertySource(
        properties = {
            "app.http-client.github.connect-timeout=500ms",
            "app.http-client.github.read-timeout=700ms",
            "resilience4j.retry.instances.github.max-attempts=3",
            "resilience4j.retry.instances.github.wait-duration=150ms",
            "resilience4j.circuitbreaker.instances.github.sliding-window-size=3",
            "resilience4j.circuitbreaker.instances.github.minimum-number-of-calls=3",
            "resilience4j.circuitbreaker.instances.github.failure-rate-threshold=50",
            "resilience4j.circuitbreaker.instances.github.wait-duration-in-open-state=1s",
            "resilience4j.circuitbreaker.instances.github.permitted-number-of-calls-in-half-open-state=2",
            "resilience4j.circuitbreaker.instances.github.automatic-transition-from-open-to-half-open-enabled=false"
        })
class ResilientGitHubClientTest extends KafkaContainersConfiguration {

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
    static void overrideGitHub(DynamicPropertyRegistry registry) {
        registry.add("app.github.base-url", wireMock::baseUrl);
        registry.add("app.github.token", () -> "test-token");
    }

    @Autowired
    ResilientGitHubClient client;

    @Autowired
    CircuitBreakerRegistry cbRegistry;

    @Autowired
    io.github.resilience4j.retry.RetryRegistry retryRegistry;

    @BeforeEach
    void resetState() {
        wireMock.resetAll();
        CircuitBreaker cb = cbRegistry.circuitBreaker("github");
        cb.reset();
        cb.transitionToClosedState();
    }

    @Test
    @Order(4)
    void timeout_returnsFallback_whenServerIsSlow() {
        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse().withFixedDelay(3000).withStatus(200).withBody("{}")));

        long start = System.currentTimeMillis();
        var result = client.getRepository("o", "r");
        long elapsed = System.currentTimeMillis() - start;

        assertThat(result).as("fallback returns null on timeout").isNull();
        assertThat(elapsed).isLessThan(5000);
    }

    @Test
    @Order(1)
    void retry_isPerformedOnRetryableStatuses() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(500)));

        client.getRepository("o", "r");

        wireMock.verify(3, getRequestedFor(anyUrl()));
    }

    @Test
    @Order(2)
    void noRetry_on4xx() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(400)));

        var result = client.getRepository("o", "r");

        assertThat(result).as("fallback returns null").isNull();
        wireMock.verify(1, getRequestedFor(anyUrl()));
    }

    @Test
    @Order(3)
    void retry_respectsConstantBackoff() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(500)));

        long start = System.currentTimeMillis();
        client.getRepository("o", "r");
        long elapsed = System.currentTimeMillis() - start;

        assertThat(elapsed).as("at least 2 backoff intervals").isGreaterThanOrEqualTo(300);
        wireMock.verify(3, getRequestedFor(anyUrl()));
    }

    @Test
    @Order(5)
    void circuitBreaker_opensOnRepeatedFailures() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(500)));

        CircuitBreaker cb = cbRegistry.circuitBreaker("github");
        for (int i = 0; i < 5; i++) {
            client.getRepository("o", "r");
        }

        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int callsBefore = wireMock.getAllServeEvents().size();
        client.getRepository("o", "r");
        int callsAfter = wireMock.getAllServeEvents().size();
        assertThat(callsAfter).as("OPEN CB should not hit network").isEqualTo(callsBefore);
    }

    @Test
    @Order(6)
    void circuitBreaker_halfOpenToClosed_onSuccessfulProbes() {
        CircuitBreaker cb = cbRegistry.circuitBreaker("github");
        cb.transitionToOpenState();
        cb.transitionToHalfOpenState();

        wireMock.stubFor(get(anyUrl()).willReturn(okJson("{}")));

        for (int i = 0; i < 2; i++) {
            client.getRepository("o", "r");
        }

        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    @Order(7)
    void circuitBreaker_halfOpenToOpen_onFailingProbes() {
        CircuitBreaker cb = cbRegistry.circuitBreaker("github");
        cb.transitionToOpenState();
        cb.transitionToHalfOpenState();

        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(500)));

        for (int i = 0; i < 2; i++) {
            client.getRepository("o", "r");
        }

        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
