package co.novatec.applications;
import co.novatec.applications.api.*;
import co.novatec.applications.application.*;
import co.novatec.applications.domain.*;
import co.novatec.applications.infrastructure.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"spring.rabbitmq.listener.simple.auto-startup=false", "spring.rabbitmq.password=test"})
@AutoConfigureMockMvc
@Testcontainers
class ApplicationIntegrationIT {
    @Container static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
    }
    @Autowired ApplicationService service;
    @Autowired ProductDeactivatedConsumer consumer;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @MockitoBean ProductGateway products;
    @BeforeEach void clear() {
        jdbc.execute("TRUNCATE applications, product_lifecycle");
        when(products.find("P1")).thenReturn(Optional.of(snapshot(0)));
    }
    ProductGateway.ProductSnapshot snapshot(long version) {
        return new ProductGateway.ProductSnapshot("P1", "ACTIVE", co.novatec.applications.domain.Currency.COP, new BigDecimal("100"), version);
    }
    ApplicationInput input(String customer) { return new ApplicationInput(customer, "P1", new BigDecimal("100"), co.novatec.applications.domain.Currency.COP); }
    ProductDeactivated event(long version) { return new ProductDeactivated(UUID.randomUUID(), 1, "P1", version, Instant.now(), "integration-test"); }
    @Test void eventRejectsPendingOnlyAndCanBeRepeated() {
        var approved = service.create(input("111")); service.approve(approved.id());
        var pending = service.create(input("222"));
        var event = event(1); consumer.receive(event); consumer.receive(event);
        assertThat(service.get(approved.id()).status()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(service.get(pending.id()).rejectionReason()).isEqualTo("producto desactivado");
        assertThat(service.get(pending.id()).status()).isEqualTo(ApplicationStatus.REJECTED);
    }
    @Test void delayedOldEventDoesNotRejectReactivatedProductApplications() {
        consumer.receive(event(1));
        when(products.find("P1")).thenReturn(Optional.of(snapshot(2)));
        var fresh = service.create(input("111"));
        consumer.receive(event(1));
        assertThat(service.get(fresh.id()).status()).isEqualTo(ApplicationStatus.PENDING);
    }
    @Test void eventArrivingBeforeInsertRejectsStaleRestSnapshot() {
        consumer.receive(event(1));
        assertThat(service.create(input("111")).status()).isEqualTo(ApplicationStatus.REJECTED);
    }
    @Test void concurrentRequestsCreateOnlyOnePending() throws Exception {
        var barrier = new CyclicBarrier(2);
        when(products.find("P1")).thenAnswer(call -> { barrier.await(5, TimeUnit.SECONDS); return Optional.of(snapshot(0)); });
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> submit = () -> {
                try { service.create(input("111")); return true; }
                catch (ApiException ex) { assertThat(ex.status().value()).isEqualTo(409); return false; }
            };
            var a = executor.submit(submit); var b = executor.submit(submit);
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications WHERE status='PENDING'", Integer.class)).isEqualTo(1);
    }
    @Test void partialUniqueIndexEnforcesInvariantIndependentlyOfService() {
        service.create(input("111"));
        assertThatThrownBy(() -> jdbc.update("""
            INSERT INTO applications(id, customer_document, product_code, initial_amount, currency,
                product_version, status, created_at, updated_at, version)
            VALUES (?, '111', 'P1', 100, 'COP', 0, 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
            """, UUID.randomUUID())).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
    @Test void openApiDocumentsBusinessRejectionAndTemporaryFailures() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.info.title").value("Solicitudes de apertura"))
            .andExpect(jsonPath("$.paths['/api/applications'].post.responses['201']").exists())
            .andExpect(jsonPath("$.paths['/api/applications'].post.responses['503']").exists())
            .andExpect(jsonPath("$.paths['/api/applications/{id}/approve'].post").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/actuator/info")).andExpect(status().isOk())
            .andExpect(jsonPath("$.productsCircuitBreaker.state").value("CLOSED"));
    }
    @Test void outageReturns503WithoutPersistingAndListsByCustomer() throws Exception {
        when(products.find("P1")).thenThrow(new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Intente más tarde"));
        mvc.perform(post("/api/applications").contentType("application/json")
            .content("{\"customerDocument\":\"111\",\"productCode\":\"P1\",\"initialAmount\":100,\"currency\":\"COP\"}"))
            .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isZero();
        doReturn(Optional.of(snapshot(0))).when(products).find("P1");
        service.create(input("111")); service.create(input("222"));
        mvc.perform(get("/api/applications").param("customerDocument", "111"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }
}
