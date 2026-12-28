package co.novatec.applications.api;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
public class OpenApiConfig {
    @Bean OpenAPI apiDocumentation() {
        return new OpenAPI().info(new Info().title("Solicitudes de apertura").version("1.0.0")
            .description("Validación de productos por REST y aprobación de solicitudes. Los rechazos de negocio se persisten y devuelven 201. Entorno de evaluación sin autenticación. Montos en la moneda indicada; tasa anual expresada en porcentaje."));
    }
}
