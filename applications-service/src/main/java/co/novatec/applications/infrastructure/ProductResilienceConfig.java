package co.novatec.applications.infrastructure;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProductResilienceConfig {
    @Bean
    CircuitBreaker productsCircuitBreaker(
            @Value("${products.circuit-breaker.window-size:10}") int windowSize,
            @Value("${products.circuit-breaker.minimum-calls:5}") int minimumCalls,
            @Value("${products.circuit-breaker.failure-threshold:50}") float failureThreshold,
            @Value("${products.circuit-breaker.open-seconds:15}") long openSeconds,
            @Value("${products.circuit-breaker.half-open-calls:2}") int halfOpenCalls) {
        var config = CircuitBreakerConfig.custom()
            .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
            .slidingWindowSize(windowSize)
            .minimumNumberOfCalls(minimumCalls)
            .failureRateThreshold(failureThreshold)
            .waitDurationInOpenState(Duration.ofSeconds(openSeconds))
            .permittedNumberOfCallsInHalfOpenState(halfOpenCalls)
            .build();
        var breaker = CircuitBreaker.of("products", config);
        var log = LoggerFactory.getLogger(ProductResilienceConfig.class);
        breaker.getEventPublisher().onStateTransition(event ->
            log.info("Circuit breaker products: {}", event.getStateTransition()));
        return breaker;
    }

    @Bean
    InfoContributor productsCircuitBreakerInfo(CircuitBreaker productsCircuitBreaker) {
        return builder -> builder.withDetail("productsCircuitBreaker", Map.of(
            "state", productsCircuitBreaker.getState().name(),
            "bufferedCalls", productsCircuitBreaker.getMetrics().getNumberOfBufferedCalls(),
            "failedCalls", productsCircuitBreaker.getMetrics().getNumberOfFailedCalls(),
            "failureRate", productsCircuitBreaker.getMetrics().getFailureRate(),
            "notPermittedCalls", productsCircuitBreaker.getMetrics().getNumberOfNotPermittedCalls()));
    }
}
