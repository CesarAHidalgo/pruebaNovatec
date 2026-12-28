package co.novatec.products.application;
import co.novatec.products.api.*;
import co.novatec.products.domain.*;
import co.novatec.products.infrastructure.*;
import java.math.BigDecimal;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional
public class ProductService {
    private final ProductRepository repository;
    private final OutboxStore outbox;
    public ProductService(ProductRepository repository, OutboxStore outbox) { this.repository = repository; this.outbox = outbox; }
    public ProductView create(ProductInput in) {
        validateCurrency(in);
        if (repository.existsById(in.code())) throw new ApiException(HttpStatus.CONFLICT, "El código del producto ya existe.");
        Product p = repository.saveAndFlush(new Product(in.code(), in.name(), in.type(), in.description(),
            in.annualRate(), in.minimumAmount(), in.currency(), in.status()));
        if (p.getStatus() == ProductStatus.INACTIVE) outbox.recordDeactivation(p.getCode(), p.getVersion());
        return ProductView.from(p);
    }
    @Transactional(readOnly=true)
    public ProductView get(String code) { return ProductView.from(find(code)); }
    @Transactional(readOnly=true)
    public Page<ProductView> list(ProductType type, ProductStatus status, BigDecimal min, BigDecimal max, int page, int size) {
        if (min != null && max != null && min.compareTo(max) > 0) throw new ApiException(HttpStatus.BAD_REQUEST, "El rango de tasa es inválido.");
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();
        if (type != null) spec = spec.and((root,q,cb) -> cb.equal(root.get("type"), type));
        if (status != null) spec = spec.and((root,q,cb) -> cb.equal(root.get("status"), status));
        if (min != null) spec = spec.and((root,q,cb) -> cb.greaterThanOrEqualTo(root.get("annualRate"), min));
        if (max != null) spec = spec.and((root,q,cb) -> cb.lessThanOrEqualTo(root.get("annualRate"), max));
        return repository.findAll(spec, PageRequest.of(page, size, Sort.by("code"))).map(ProductView::from);
    }
    public ProductView update(String code, ProductInput in) {
        Product p = find(code);
        if (!code.equals(in.code())) throw new ApiException(HttpStatus.CONFLICT, "El código del producto no se puede modificar.");
        if (p.getStatus() == ProductStatus.INACTIVE) throw new ApiException(HttpStatus.CONFLICT, "Reactive el producto antes de modificarlo.");
        if (in.status() != p.getStatus()) throw new ApiException(HttpStatus.CONFLICT, "Use la operación de estado para activar o desactivar.");
        validateCurrency(in);
        p.change(in.name(), in.type(), in.description(), in.annualRate(), in.minimumAmount(), in.currency());
        return ProductView.from(repository.saveAndFlush(p));
    }
    public ProductView changeStatus(String code, ProductStatus status) {
        Product p = find(code);
        if (p.getStatus() == status) return ProductView.from(p);
        p.changeStatus(status);
        repository.saveAndFlush(p);
        if (status == ProductStatus.INACTIVE) outbox.recordDeactivation(code, p.getVersion());
        return ProductView.from(p);
    }
    private Product find(String code) {
        return repository.findById(code).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Producto no encontrado."));
    }
    private void validateCurrency(ProductInput in) {
        if (in.currency() == Currency.USD && in.type() != ProductType.SAVINGS_ACCOUNT && in.type() != ProductType.CDT)
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "USD solo se permite en cuentas de ahorros o CDT.");
    }
}
