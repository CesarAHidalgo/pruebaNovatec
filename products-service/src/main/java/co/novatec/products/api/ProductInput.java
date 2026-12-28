package co.novatec.products.api;
import co.novatec.products.domain.*;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
public record ProductInput(
    @NotBlank @Pattern(regexp="[A-Z0-9_-]{1,40}") @Schema(example="AHORRO_COP") String code,
    @NotBlank @Size(max=120) @Schema(example="Ahorro flexible") String name,
    @NotNull @Schema(example="SAVINGS_ACCOUNT") ProductType type,
    @NotBlank @Size(max=1000) @Schema(example="Cuenta de ahorros en pesos") String description,
    @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3, fraction=4) @Schema(example="5.25") BigDecimal annualRate,
    @NotNull @DecimalMin("0") @Digits(integer=16, fraction=2) @Schema(example="100000") BigDecimal minimumAmount,
    @NotNull @Schema(example="COP") Currency currency,
    @NotNull @Schema(example="ACTIVE") ProductStatus status) {}
