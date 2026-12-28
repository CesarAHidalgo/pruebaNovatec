package co.novatec.products.infrastructure;
import co.novatec.products.domain.Product;
import org.springframework.data.jpa.repository.*;
public interface ProductRepository extends JpaRepository<Product, String>, JpaSpecificationExecutor<Product> {}
