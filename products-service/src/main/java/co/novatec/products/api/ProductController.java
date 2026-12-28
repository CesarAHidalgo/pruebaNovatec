package co.novatec.products.api;
import co.novatec.products.application.ProductService;
import co.novatec.products.domain.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@Tag(name="Productos")
@ApiResponses({
    @ApiResponse(responseCode="400", description="Entrada inválida", content=@Content(mediaType="application/problem+json", schema=@Schema(implementation=ProblemDetail.class))),
    @ApiResponse(responseCode="500", description="Error interno", content=@Content(mediaType="application/problem+json", schema=@Schema(implementation=ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/products")
@Validated
public class ProductController {
    private final ProductService service;
    public ProductController(ProductService service) { this.service = service; }
    @Operation(summary="Registrar producto", description="Código único e inmutable. USD solo para ahorros o CDT.")
    @ApiResponse(responseCode="201", description="Producto creado")
    @ApiResponse(responseCode="409", description="Código duplicado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="422", description="Combinación de moneda y tipo no permitida", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @PostMapping
    ResponseEntity<ProductView> create(@Valid @RequestBody ProductInput input) {
        var product = service.create(input);
        return ResponseEntity.created(URI.create("/api/products/" + product.code())).body(product);
    }
    @Operation(summary="Consultar producto por código", description="Incluye productos inactivos para la validación entre servicios.")
    @ApiResponse(responseCode="404", description="Producto no encontrado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @GetMapping("/{code}") ProductView get(@PathVariable String code) { return service.get(code); }
    @Operation(summary="Listar catálogo", description="Paginación desde cero. Filtros combinables; rango de tasa inclusivo. Activos por defecto.")
    @GetMapping
    Page<ProductView> list(@RequestParam(required=false) ProductType type,
        @RequestParam(defaultValue="ACTIVE") ProductStatus status,
        @RequestParam(required=false) @DecimalMin("0") @DecimalMax("100") BigDecimal minRate,
        @RequestParam(required=false) @DecimalMin("0") @DecimalMax("100") BigDecimal maxRate,
        @RequestParam(defaultValue="0") @Min(0) int page,
        @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(type, status, minRate, maxRate, page, size);
    }
    @Operation(summary="Actualizar producto activo", description="Enviar el mismo código y estado. Reactivar antes de modificar un producto inactivo.")
    @ApiResponse(responseCode="409", description="Producto inactivo o cambio de código/estado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="404", description="Producto no encontrado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="422", description="Moneda incompatible con el tipo", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @PutMapping("/{code}") ProductView update(@PathVariable String code, @Valid @RequestBody ProductInput input) {
        return service.update(code, input);
    }
    public record StatusInput(@NotNull ProductStatus status) {}
    @Operation(summary="Activar o desactivar producto", description="Desactivar registra un evento que rechaza las solicitudes pendientes de manera asíncrona. Repetir estado es idempotente.")
    @ApiResponse(responseCode="404", description="Producto no encontrado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="409", description="Modificación concurrente", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @PatchMapping("/{code}/status") ProductView status(@PathVariable String code, @Valid @RequestBody StatusInput input) {
        return service.changeStatus(code, input.status());
    }
}
