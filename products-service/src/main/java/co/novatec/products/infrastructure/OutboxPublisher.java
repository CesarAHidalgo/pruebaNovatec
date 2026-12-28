package co.novatec.products.infrastructure;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.slf4j.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
@ConditionalOnProperty(name="outbox.enabled", havingValue="true", matchIfMissing=true)
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    public OutboxPublisher(JdbcTemplate jdbc, RabbitTemplate rabbit) { this.jdbc = jdbc; this.rabbit = rabbit; }
    @Scheduled(fixedDelayString="${outbox.delay-ms:1000}")
    @Transactional
    public void publish() {
        var events = jdbc.queryForList("SELECT id, payload FROM outbox_events WHERE sent_at IS NULL ORDER BY created_at LIMIT 20 FOR UPDATE SKIP LOCKED");
        for (var event : events) {
            String id = event.get("id").toString();
            var confirmation = new CorrelationData(id);
            var message = MessageBuilder.withBody(event.get("payload").toString().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).setMessageId(id)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
            try {
                rabbit.send(MessagingConfig.EXCHANGE, MessagingConfig.ROUTING_KEY, message, confirmation);
                var result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) throw new IllegalStateException("Evento no confirmado o sin ruta");
                jdbc.update("UPDATE outbox_events SET sent_at = CURRENT_TIMESTAMP WHERE id = ?", event.get("id"));
                log.info("Evento publicado id={}", id);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("Evento {} pendiente de reintento: {}", id, ex.getMessage());
                return;
            }
        }
    }
}
