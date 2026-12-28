package co.novatec.applications.infrastructure;
import co.novatec.applications.api.ApiException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
class RestProductGatewayTest {
    HttpServer server;
    RestProductGateway gateway;
    int status = 200;
    String body = "{\"code\":\"P1\",\"status\":\"ACTIVE\",\"currency\":\"COP\",\"minimumAmount\":100,\"version\":0,\"name\":\"Ahorro\"}";
    long delay;
    AtomicReference<String> receivedCorrelation = new AtomicReference<>();
    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/products/P1", exchange -> {
            receivedCorrelation.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
            if (delay > 0) try { Thread.sleep(delay); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, payload.length);
            try (var out = exchange.getResponseBody()) { out.write(payload); }
        });
        server.start();
        gateway = new RestProductGateway(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(), 1000, CircuitBreaker.ofDefaults("test"));
    }
    @AfterEach void stop() { server.stop(0); MDC.clear(); }
    @Test void deserializesRealHttpResponseAndPropagatesCorrelation() {
        MDC.put("correlationId", "test-123");
        var product = gateway.find("P1").orElseThrow();
        assertThat(product.minimumAmount()).isEqualByComparingTo("100");
        assertThat(receivedCorrelation.get()).isEqualTo("test-123");
    }
    @Test void maps404ToMissingProduct() { status = 404; assertThat(gateway.find("P1")).isEmpty(); }
    @Test void maps500ToTemporaryFailure() {
        status = 500;
        assertThatThrownBy(() -> gateway.find("P1")).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status().value()).isEqualTo(503));
    }
    @Test void timesOutWithoutAcceptingProduct() {
        delay = 500;
        gateway = new RestProductGateway(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(), 100, CircuitBreaker.ofDefaults("timeout-test"));
        assertThatThrownBy(() -> gateway.find("P1")).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status().value()).isEqualTo(503));
    }
    @Test void incompleteResponseFailsClosed() {
        body = "{\"code\":\"P1\"}";
        assertThatThrownBy(() -> gateway.find("P1")).isInstanceOf(ApiException.class);
    }
    @Test void invalidJsonFailsClosed() {
        body = "not-json";
        assertThatThrownBy(() -> gateway.find("P1")).isInstanceOf(ApiException.class);
    }
}
