package co.novatec.products.api;
import co.novatec.products.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record ProductInput(
    @NotBlank @Pattern(regexp="[A-Z0-9_-]{1,40}") String code,
    @NotBlank @Size(max=120) String name,
    @NotNull ProductType type,
    @NotBlank @Size(max=1000) String description,
    @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3, fraction=4) BigDecimal annualRate,
    @NotNull @DecimalMin("0") @Digits(integer=16, fraction=2) BigDecimal minimumAmount,
    @NotNull Currency currency,
    @NotNull ProductStatus status) {}
