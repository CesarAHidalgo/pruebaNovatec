package co.novatec.applications.infrastructure;
import java.time.Instant;
import java.util.UUID;
public record ProductDeactivated(UUID eventId, int schemaVersion, String productCode,
                                 long productVersion, Instant occurredAt, String correlationId) {}
