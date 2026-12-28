package co.novatec.products.api;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
public class OpenApiConfig {
    @Bean OpenAPI apiDocumentation() {
        return new OpenAPI().info(new Info().title("Catálogo de productos").version("1.0.0")
            .description("Gestión del catálogo financiero, filtros y cambios de estado. Entorno de evaluación sin autenticación. Montos en la moneda indicada; tasa anual expresada en porcentaje."));
    }
}
