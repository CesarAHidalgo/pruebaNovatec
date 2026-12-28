package co.novatec.applications.infrastructure;

import co.novatec.applications.api.ApiException;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

class ProductCircuitBreakerTest {
    HttpServer server;
    CircuitBreaker breaker;
    RestProductGateway gateway;
    final AtomicInteger received = new AtomicInteger();
    int responseStatus = 500;
    String body = "{\"code\":\"P1\",\"status\":\"ACTIVE\",\"currency\":\"COP\",\"minimumAmount\":100,\"version\":0}";

    @BeforeEach void start() throws Exception {
        breaker = CircuitBreaker.of("products-test", CircuitBreakerConfig.custom()
            .slidingWindowSize(4).minimumNumberOfCalls(2).failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofSeconds(60)).permittedNumberOfCallsInHalfOpenState(2).build());
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/products/P1", exchange -> {
            received.incrementAndGet();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
        });
        server.start();
        gateway = new RestProductGateway(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(), 1000, breaker);
    }
    @AfterEach void stop() { server.stop(0); }
    void fails() {
        assertThatThrownBy(() -> gateway.find("P1")).isInstanceOfSatisfying(ApiException.class,
            ex -> assertThat(ex.status().value()).isEqualTo(503));
    }
    void open() { fails(); fails(); assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN); }

    @Test void opensAfterFailuresAndStopsHttpTraffic() {
        open(); fails(); fails();
        assertThat(received.get()).isEqualTo(2);
        assertThat(breaker.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(2);
    }
    @Test void notFoundIsBusinessResponseAndDoesNotOpenCircuit() {
        responseStatus = 404;
        for (int i = 0; i < 8; i++) assertThat(gateway.find("P1")).isEmpty();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
    }
    @Test void invalidPayloadCountsAsTechnicalFailure() {
        responseStatus = 200; body = "{}"; open();
    }
    @Test void halfOpenClosesOnlyAfterSuccessfulProbes() {
        open(); breaker.transitionToHalfOpenState(); responseStatus = 200;
        assertThat(gateway.find("P1")).isPresent();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        assertThat(gateway.find("P1")).isPresent();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
    @Test void failedHalfOpenProbesReopenCircuit() {
        open(); breaker.transitionToHalfOpenState(); fails(); fails();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
    @Test void waitPeriodAllowsAutomaticRecoveryOnNextCall() {
        breaker = CircuitBreaker.of("short-wait", CircuitBreakerConfig.custom()
            .slidingWindowSize(2).minimumNumberOfCalls(2)
            .waitDurationInOpenState(Duration.ofMillis(100)).permittedNumberOfCallsInHalfOpenState(1).build());
        gateway = new RestProductGateway(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(), 1000, breaker);
        open(); responseStatus = 200;
        await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> assertThat(gateway.find("P1")).isPresent());
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
