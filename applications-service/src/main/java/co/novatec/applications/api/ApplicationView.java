package co.novatec.applications.api;
import co.novatec.applications.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record ApplicationView(UUID id, String customerDocument, String productCode, BigDecimal initialAmount,
    Currency currency, ApplicationStatus status, String rejectionReason, Instant createdAt, Instant updatedAt) {
    public static ApplicationView from(Application a) {
        return new ApplicationView(a.getId(), a.getCustomerDocument(), a.getProductCode(), a.getInitialAmount(),
            a.getCurrency(), a.getStatus(), a.getRejectionReason(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
