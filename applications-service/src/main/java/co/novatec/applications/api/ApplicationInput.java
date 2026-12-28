package co.novatec.applications.api;
import co.novatec.applications.domain.Currency;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record ApplicationInput(
    @NotBlank @Pattern(regexp="[A-Za-z0-9-]{3,30}") String customerDocument,
    @NotBlank @Pattern(regexp="[A-Z0-9_-]{1,40}") String productCode,
    @NotNull @DecimalMin("0") @Digits(integer=16, fraction=2) BigDecimal initialAmount,
    @NotNull Currency currency) {}
