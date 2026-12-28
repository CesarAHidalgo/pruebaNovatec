package co.novatec.applications.infrastructure;
import co.novatec.applications.domain.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ApplicationRepository extends JpaRepository<Application, UUID> {
    boolean existsByCustomerDocumentAndProductCodeAndStatus(String document, String code, ApplicationStatus status);
    Page<Application> findByCustomerDocument(String document, Pageable pageable);
}
