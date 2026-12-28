package co.novatec.products.infrastructure;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
@Component
public class OutboxStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public OutboxStore(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }
    public void recordDeactivation(String code, long version) {
        var event = new ProductDeactivated(UUID.randomUUID(), 1, code, version, Instant.now(), MDC.get("correlationId"));
        try {
            jdbc.update("INSERT INTO outbox_events(id, payload, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                event.eventId(), mapper.writeValueAsString(event));
        } catch (JsonProcessingException e) { throw new IllegalStateException("No se pudo serializar el evento", e); }
    }
}
