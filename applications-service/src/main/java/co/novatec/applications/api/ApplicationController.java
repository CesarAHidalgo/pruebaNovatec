package co.novatec.applications.api;
import co.novatec.applications.application.ApplicationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/applications")
@Validated
public class ApplicationController {
    private final ApplicationService service;
    public ApplicationController(ApplicationService service) { this.service = service; }
    @PostMapping
    ResponseEntity<ApplicationView> create(@Valid @RequestBody ApplicationInput input) {
        var result = service.create(input);
        return ResponseEntity.created(URI.create("/api/applications/" + result.id())).body(result);
    }
    @GetMapping("/{id}") ApplicationView get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping
    Page<ApplicationView> list(@RequestParam @Pattern(regexp="[A-Za-z0-9-]{3,30}") String customerDocument,
        @RequestParam(defaultValue="0") @Min(0) int page,
        @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(customerDocument, page, size);
    }
    @PostMapping("/{id}/approve") ApplicationView approve(@PathVariable UUID id) { return service.approve(id); }
}
