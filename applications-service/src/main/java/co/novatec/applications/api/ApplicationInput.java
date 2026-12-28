package co.novatec.applications.api;
import co.novatec.applications.domain.Currency;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
public record ApplicationInput(
    @NotBlank @Pattern(regexp="[A-Za-z0-9-]{3,30}") @Schema(example="100000001") String customerDocument,
    @NotBlank @Pattern(regexp="[A-Z0-9_-]{1,40}") @Schema(example="AHORRO_COP") String productCode,
    @NotNull @DecimalMin("0") @Digits(integer=16, fraction=2) @Schema(example="150000") BigDecimal initialAmount,
    @NotNull @Schema(example="COP") Currency currency) {}
