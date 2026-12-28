package co.novatec.products;
import co.novatec.products.api.*;
import co.novatec.products.application.ProductService;
import co.novatec.products.domain.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"outbox.enabled=false", "spring.rabbitmq.listener.simple.auto-startup=false", "spring.rabbitmq.password=test"})
@AutoConfigureMockMvc
@Testcontainers
class ProductIntegrationIT {
    @Container static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
    }
    @Autowired ProductService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @BeforeEach void clear() { jdbc.execute("TRUNCATE products, outbox_events"); }
    ProductInput input(String code, ProductType type, String rate) {
        return new ProductInput(code, "Producto " + code, type, "Descripción", new BigDecimal(rate), new BigDecimal("100"), Currency.COP, ProductStatus.ACTIVE);
    }
    @Test void statusChangeAndOutboxArePersistedTogether() {
        service.create(input("P1", ProductType.CDT, "5"));
        var inactive = service.changeStatus("P1", ProductStatus.INACTIVE);
        assertThat(inactive.version()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE sent_at IS NULL", Integer.class)).isEqualTo(1);
        service.changeStatus("P1", ProductStatus.INACTIVE);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events", Integer.class)).isEqualTo(1);
        var active = service.changeStatus("P1", ProductStatus.ACTIVE);
        assertThat(active.version()).isEqualTo(2);
        service.update("P1", input("P1", ProductType.CDT, "8"));
        assertThat(service.get("P1").annualRate()).isEqualByComparingTo("8");
    }
    @Test void databaseProtectsUniqueCode() {
        service.create(input("P1", ProductType.CDT, "5"));
        assertThatThrownBy(() -> service.create(input("P1", ProductType.CDT, "5"))).isInstanceOf(ApiException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM products", Integer.class)).isEqualTo(1);
    }
    @Test void outboxFailureRollsBackProductDeactivation() {
        service.create(input("P1", ProductType.CDT, "5"));
        jdbc.execute("CREATE FUNCTION simulate_outbox_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'simulated failure'; END; $$");
        jdbc.execute("CREATE TRIGGER fail_outbox BEFORE INSERT ON outbox_events FOR EACH ROW EXECUTE FUNCTION simulate_outbox_failure()");
        try {
            assertThatThrownBy(() -> service.changeStatus("P1", ProductStatus.INACTIVE))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(service.get("P1").status()).isEqualTo(ProductStatus.ACTIVE);
            assertThat(service.get("P1").version()).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events", Integer.class)).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER fail_outbox ON outbox_events");
            jdbc.execute("DROP FUNCTION simulate_outbox_failure()");
        }
    }
    @Test void combinesFiltersAndPaginates() throws Exception {
        service.create(input("P1", ProductType.CDT, "5"));
        service.create(input("P2", ProductType.CDT, "8"));
        service.create(input("P3", ProductType.SAVINGS_ACCOUNT, "5"));
        service.changeStatus("P2", ProductStatus.INACTIVE);
        mvc.perform(get("/api/products").param("type", "CDT").param("minRate", "4").param("maxRate", "6").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].code").value("P1"));
        mvc.perform(get("/api/products").param("status", "INACTIVE"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].code").value("P2"));
    }
    @Test void apiReportsInvalidInputAndMissingRecords() throws Exception {
        mvc.perform(post("/api/products").contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
        mvc.perform(get("/api/products/MISSING").header("X-Correlation-ID", "check-404"))
            .andExpect(status().isNotFound()).andExpect(header().string("X-Correlation-ID", "check-404"))
            .andExpect(jsonPath("$.correlationId").value("check-404"));
        mvc.perform(get("/api/products").param("size", "0")).andExpect(status().isBadRequest());
    }
    @Test void openApiDocumentsCatalogAndSwaggerIsServed() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.info.title").value("Catálogo de productos"))
            .andExpect(jsonPath("$.paths['/api/products'].post.responses['201']").exists())
            .andExpect(jsonPath("$.paths['/api/products/{code}/status'].patch").exists())
            .andExpect(jsonPath("$.components.schemas.ProductInput.properties.currency.enum").isArray());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
