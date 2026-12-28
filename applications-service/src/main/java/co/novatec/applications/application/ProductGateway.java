package co.novatec.applications.application;
import java.math.BigDecimal;
import java.util.Optional;
import co.novatec.applications.domain.Currency;
public interface ProductGateway {
    record ProductSnapshot(String code, String status, Currency currency, BigDecimal minimumAmount, Long version) {}
    Optional<ProductSnapshot> find(String code);
}
