package co.novatec.applications.application;
import co.novatec.applications.api.*;
import co.novatec.applications.domain.*;
import co.novatec.applications.infrastructure.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional
public class ApplicationService {
    private final ApplicationRepository repository;
    private final ProductGateway products;
    private final ProductLifecycleStore lifecycle;
    public ApplicationService(ApplicationRepository repository, ProductGateway products, ProductLifecycleStore lifecycle) {
        this.repository = repository; this.products = products; this.lifecycle = lifecycle;
    }
    public ApplicationView create(ApplicationInput in) {
        var product = products.find(in.productCode());
        // The row lock closes the race between the remote lookup, insertion and a deactivation event.
        long lastDeactivated = lifecycle.lock(in.productCode());
        if (repository.existsByCustomerDocumentAndProductCodeAndStatus(in.customerDocument(), in.productCode(), ApplicationStatus.PENDING))
            throw new ApiException(HttpStatus.CONFLICT, "El cliente ya tiene una solicitud pendiente para este producto.");
        String reason = null;
        Long productVersion = null;
        if (product.isEmpty()) reason = "producto no encontrado";
        else {
            var p = product.get(); productVersion = p.version();
            if (!"ACTIVE".equals(p.status()) || p.version() <= lastDeactivated) reason = "producto desactivado";
            else if (p.currency() != in.currency()) reason = "la moneda no coincide con el producto";
            else if (in.initialAmount().compareTo(p.minimumAmount()) < 0) reason = "monto inicial inferior al mínimo";
        }
        return ApplicationView.from(repository.saveAndFlush(new Application(in.customerDocument(), in.productCode(),
            in.initialAmount(), in.currency(), productVersion, reason)));
    }
    public ApplicationView approve(UUID id) {
        Application application = find(id);
        long lastDeactivated = lifecycle.lock(application.getProductCode());
        if (application.getStatus() != ApplicationStatus.PENDING)
            throw new ApiException(HttpStatus.CONFLICT, "Solo se puede aprobar una solicitud pendiente.");
        var product = products.find(application.getProductCode())
            .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "El producto ya no existe."));
        if (!"ACTIVE".equals(product.status()) || application.getProductVersion() <= lastDeactivated)
            throw new ApiException(HttpStatus.CONFLICT, "El producto fue desactivado; la solicitud no puede aprobarse.");
        application.approve();
        return ApplicationView.from(repository.saveAndFlush(application));
    }
    @Transactional(readOnly=true)
    public ApplicationView get(UUID id) { return ApplicationView.from(find(id)); }
    @Transactional(readOnly=true)
    public Page<ApplicationView> list(String document, int page, int size) {
        return repository.findByCustomerDocument(document, PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id"))))
            .map(ApplicationView::from);
    }
    private Application find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Solicitud no encontrada."));
    }
}
