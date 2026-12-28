package co.novatec.products.api;
import co.novatec.products.application.ProductService;
import co.novatec.products.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/products")
@Validated
public class ProductController {
    private final ProductService service;
    public ProductController(ProductService service) { this.service = service; }
    @PostMapping
    ResponseEntity<ProductView> create(@Valid @RequestBody ProductInput input) {
        var product = service.create(input);
        return ResponseEntity.created(URI.create("/api/products/" + product.code())).body(product);
    }
    @GetMapping("/{code}") ProductView get(@PathVariable String code) { return service.get(code); }
    @GetMapping
    Page<ProductView> list(@RequestParam(required=false) ProductType type,
        @RequestParam(defaultValue="ACTIVE") ProductStatus status,
        @RequestParam(required=false) @DecimalMin("0") @DecimalMax("100") BigDecimal minRate,
        @RequestParam(required=false) @DecimalMin("0") @DecimalMax("100") BigDecimal maxRate,
        @RequestParam(defaultValue="0") @Min(0) int page,
        @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(type, status, minRate, maxRate, page, size);
    }
    @PutMapping("/{code}") ProductView update(@PathVariable String code, @Valid @RequestBody ProductInput input) {
        return service.update(code, input);
    }
    public record StatusInput(@NotNull ProductStatus status) {}
    @PatchMapping("/{code}/status") ProductView status(@PathVariable String code, @Valid @RequestBody StatusInput input) {
        return service.changeStatus(code, input.status());
    }
}
