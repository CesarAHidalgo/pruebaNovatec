package co.novatec.applications.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(name="applications")
public class Application {
    @Id private UUID id;
    @Column(nullable=false, updatable=false, length=30) private String customerDocument;
    @Column(nullable=false, updatable=false, length=40) private String productCode;
    @Column(nullable=false, updatable=false, precision=18, scale=2) private BigDecimal initialAmount;
    @Enumerated(EnumType.STRING) @Column(nullable=false, updatable=false, length=3) private Currency currency;
    @Column(updatable=false) private Long productVersion;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private ApplicationStatus status;
    @Column(length=255) private String rejectionReason;
    @Column(nullable=false, updatable=false) private Instant createdAt;
    @Column(nullable=false) private Instant updatedAt;
    @Version private Long version;
    protected Application() {}
    public Application(String customerDocument, String productCode, BigDecimal initialAmount,
                       Currency currency, Long productVersion, String rejectionReason) {
        this.id = UUID.randomUUID(); this.customerDocument = customerDocument; this.productCode = productCode;
        this.initialAmount = initialAmount; this.currency = currency; this.productVersion = productVersion;
        this.status = rejectionReason == null ? ApplicationStatus.PENDING : ApplicationStatus.REJECTED;
        this.rejectionReason = rejectionReason; this.createdAt = Instant.now(); this.updatedAt = createdAt;
    }
    public void approve() {
        if (status != ApplicationStatus.PENDING) throw new IllegalStateException("Solo se aprueban solicitudes pendientes");
        status = ApplicationStatus.APPROVED; updatedAt = Instant.now();
    }
    public UUID getId() { return id; }
    public String getCustomerDocument() { return customerDocument; }
    public String getProductCode() { return productCode; }
    public BigDecimal getInitialAmount() { return initialAmount; }
    public Currency getCurrency() { return currency; }
    public Long getProductVersion() { return productVersion; }
    public ApplicationStatus getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
