package co.novatec.products.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
@Entity
@Table(name="products")
public class Product {
    @Id @Column(length=40, updatable=false) private String code;
    @Column(nullable=false, length=120) private String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=30) private ProductType type;
    @Column(nullable=false, length=1000) private String description;
    @Column(nullable=false, precision=7, scale=4) private BigDecimal annualRate;
    @Column(nullable=false, precision=18, scale=2) private BigDecimal minimumAmount;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=3) private Currency currency;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private ProductStatus status;
    @Column(nullable=false, updatable=false) private Instant createdAt;
    @Column(nullable=false) private Instant updatedAt;
    @Version private Long version;
    protected Product() {}
    public Product(String code, String name, ProductType type, String description, BigDecimal annualRate,
                   BigDecimal minimumAmount, Currency currency, ProductStatus status) {
        this.code = code; this.createdAt = Instant.now();
        change(name, type, description, annualRate, minimumAmount, currency);
        this.status = status;
    }
    public void change(String name, ProductType type, String description, BigDecimal annualRate,
                       BigDecimal minimumAmount, Currency currency) {
        this.name = name; this.type = type; this.description = description;
        this.annualRate = annualRate; this.minimumAmount = minimumAmount; this.currency = currency;
        this.updatedAt = Instant.now();
    }
    public void changeStatus(ProductStatus status) { this.status = status; this.updatedAt = Instant.now(); }
    public String getCode() { return code; }
    public String getName() { return name; }
    public ProductType getType() { return type; }
    public String getDescription() { return description; }
    public BigDecimal getAnnualRate() { return annualRate; }
    public BigDecimal getMinimumAmount() { return minimumAmount; }
    public Currency getCurrency() { return currency; }
    public ProductStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}
