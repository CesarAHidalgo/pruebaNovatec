package co.novatec.applications.infrastructure;
import org.slf4j.*;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
public class ProductDeactivatedConsumer {
    private static final Logger log = LoggerFactory.getLogger(ProductDeactivatedConsumer.class);
    private final ProductLifecycleStore lifecycle;
    public ProductDeactivatedConsumer(ProductLifecycleStore lifecycle) { this.lifecycle = lifecycle; }
    @RabbitListener(queues=MessagingConfig.QUEUE)
    @Transactional
    public void receive(ProductDeactivated event) {
        if (event.schemaVersion() != 1 || event.eventId() == null || event.productCode() == null
            || !event.productCode().matches("[A-Z0-9_-]{1,40}") || event.productVersion() < 0 || event.occurredAt() == null)
            throw new AmqpRejectAndDontRequeueException("Evento inválido o versión no soportada");
        String correlation = event.correlationId();
        if (correlation == null || !correlation.matches("[A-Za-z0-9._-]{1,100}")) correlation = event.eventId().toString();
        MDC.put("correlationId", correlation);
        try {
            int count = lifecycle.deactivate(event.productCode(), event.productVersion());
            log.info("Evento recibido id={} product={} rejected={}", event.eventId(), event.productCode(), count);
        } finally { MDC.remove("correlationId"); }
    }
}
