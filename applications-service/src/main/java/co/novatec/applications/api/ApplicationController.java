package co.novatec.applications.api;
import co.novatec.applications.application.ApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@Tag(name="Solicitudes")
@ApiResponses({
    @ApiResponse(responseCode="400", description="Entrada inválida", content=@Content(mediaType="application/problem+json", schema=@Schema(implementation=ProblemDetail.class))),
    @ApiResponse(responseCode="500", description="Error interno", content=@Content(mediaType="application/problem+json", schema=@Schema(implementation=ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/applications")
@Validated
public class ApplicationController {
    private final ApplicationService service;
    public ApplicationController(ApplicationService service) { this.service = service; }
    @Operation(summary="Crear solicitud", description="201 también para solicitudes rechazadas por reglas de negocio; consultar status y rejectionReason. Un fallo técnico no crea una solicitud.")
    @ApiResponse(responseCode="201", description="Solicitud persistida como PENDING o REJECTED")
    @ApiResponse(responseCode="409", description="Ya existe una solicitud pendiente", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="503", description="Productos no disponible o circuito abierto. Reintentar después.", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @PostMapping
    ResponseEntity<ApplicationView> create(@Valid @RequestBody ApplicationInput input) {
        var result = service.create(input);
        return ResponseEntity.created(URI.create("/api/applications/" + result.id())).body(result);
    }
    @Operation(summary="Consultar solicitud por identificador")
    @ApiResponse(responseCode="404", description="Solicitud no encontrada", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @GetMapping("/{id}") ApplicationView get(@PathVariable UUID id) { return service.get(id); }
    @Operation(summary="Listar solicitudes de un cliente", description="Incluye pendientes, aprobadas y rechazadas. Paginación desde cero.")
    @GetMapping
    Page<ApplicationView> list(@RequestParam @Pattern(regexp="[A-Za-z0-9-]{3,30}") String customerDocument,
        @RequestParam(defaultValue="0") @Min(0) int page,
        @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(customerDocument, page, size);
    }
    @Operation(summary="Aprobar solicitud pendiente", description="Revalida disponibilidad y estado del producto. No modifica la solicitud ante un fallo técnico.")
    @ApiResponse(responseCode="404", description="Solicitud no encontrada", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="409", description="Estado incompatible o producto desactivado", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @ApiResponse(responseCode="503", description="Productos no disponible o circuito abierto", content=@Content(schema=@Schema(implementation=ProblemDetail.class)))
    @PostMapping("/{id}/approve") ApplicationView approve(@PathVariable UUID id) { return service.approve(id); }
}
