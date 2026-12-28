package co.novatec.applications.infrastructure;
import co.novatec.applications.api.ApiException;
import co.novatec.applications.application.ProductGateway;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import co.novatec.applications.domain.Currency;
import java.math.BigDecimal;
import java.util.Optional;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
@Component
public class RestProductGateway implements ProductGateway {
    private final RestClient client;
    private final CircuitBreaker circuitBreaker;
    public RestProductGateway(RestClient.Builder builder, @Value("${products.base-url}") String baseUrl,
                              @Value("${products.timeout-ms:2500}") int timeout,
                              CircuitBreaker productsCircuitBreaker) {
        this.circuitBreaker = productsCircuitBreaker;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout); factory.setReadTimeout(timeout);
        client = builder.baseUrl(baseUrl).requestFactory(factory)
            .requestInterceptor((request, body, execution) -> {
                String id = MDC.get("correlationId");
                if (id != null) request.getHeaders().set("X-Correlation-ID", id);
                return execution.execute(request, body);
            }).build();
    }
    @JsonIgnoreProperties(ignoreUnknown=true)
    record ProductResponse(String code, String status, Currency currency, BigDecimal minimumAmount, Long version) {}
    @Override
    public Optional<ProductSnapshot> find(String code) {
        try {
            return circuitBreaker.executeSupplier(() -> fetch(code));
        } catch (CallNotPermittedException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "La consulta de productos está temporalmente suspendida. Intente más tarde; la operación no se completó.");
        }
    }

    private Optional<ProductSnapshot> fetch(String code) {
        try {
            var response = client.get().uri("/api/products/{code}", code).retrieve().body(ProductResponse.class);
            if (response == null || !code.equals(response.code()) || response.version() == null
                || response.version() < 0 || response.currency() == null || response.minimumAmount() == null
                || response.minimumAmount().signum() < 0
                || !("ACTIVE".equals(response.status()) || "INACTIVE".equals(response.status())))
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Respuesta inválida de productos. Intente más tarde.");
            return Optional.of(new ProductSnapshot(response.code(), response.status(), response.currency(), response.minimumAmount(), response.version()));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Productos no está disponible. Intente más tarde; la operación no se completó.");
        }
    }
}
