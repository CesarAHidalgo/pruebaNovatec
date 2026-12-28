package co.novatec.products.api;
import co.novatec.products.domain.*;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;
class ProductValidationTest {
    @ParameterizedTest @ValueSource(strings={"-0.01", "100.0001", "1.00001"})
    void rejectsInvalidRates(String rate) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var input = new ProductInput("P1", "Ahorro", ProductType.CDT, "Descripción", new BigDecimal(rate), BigDecimal.ZERO, Currency.COP, ProductStatus.ACTIVE);
            assertThat(factory.getValidator().validate(input)).anyMatch(v -> v.getPropertyPath().toString().equals("annualRate"));
        }
    }
    @ParameterizedTest @ValueSource(strings={"0", "100"})
    void acceptsInclusiveRateBoundaries(String rate) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var input = new ProductInput("P1", "Ahorro", ProductType.CDT, "Descripción", new BigDecimal(rate), BigDecimal.ZERO, Currency.COP, ProductStatus.ACTIVE);
            assertThat(factory.getValidator().validate(input)).isEmpty();
        }
    }
    @Test void rejectsNegativeMinimum() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var input = new ProductInput("P1", "Ahorro", ProductType.CDT, "Descripción", BigDecimal.ONE, new BigDecimal("-1"), Currency.COP, ProductStatus.ACTIVE);
            assertThat(factory.getValidator().validate(input)).anyMatch(v -> v.getPropertyPath().toString().equals("minimumAmount"));
        }
    }
}
