package co.novatec.products.api;
import co.novatec.products.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
public record ProductView(String code, String name, ProductType type, String description,
    BigDecimal annualRate, BigDecimal minimumAmount, Currency currency, ProductStatus status,
    Instant createdAt, Instant updatedAt, Long version) {
    public static ProductView from(Product p) {
        return new ProductView(p.getCode(), p.getName(), p.getType(), p.getDescription(), p.getAnnualRate(),
            p.getMinimumAmount(), p.getCurrency(), p.getStatus(), p.getCreatedAt(), p.getUpdatedAt(), p.getVersion());
    }
}
