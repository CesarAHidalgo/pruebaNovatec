package co.novatec.products.infrastructure;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {
    @Mock JdbcTemplate jdbc;
    @Mock RabbitTemplate rabbit;
    @InjectMocks OutboxPublisher publisher;
    UUID id = UUID.randomUUID();
    @BeforeEach void event() {
        when(jdbc.queryForList(anyString())).thenReturn(List.of(Map.of("id", id, "payload", "{}")));
    }
    @Test void marksSentOnlyAfterBrokerAcknowledges() {
        doAnswer(call -> {
            call.<CorrelationData>getArgument(3).getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        publisher.publish();
        verify(jdbc).update(contains("sent_at"), eq(id));
    }
    @Test void brokerNackKeepsEventPending() {
        doAnswer(call -> {
            call.<CorrelationData>getArgument(3).getFuture().complete(new CorrelationData.Confirm(false, "unavailable"));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        publisher.publish();
        verify(jdbc, never()).update(anyString(), any(Object.class));
    }
    @Test void connectionFailureKeepsEventPending() {
        doThrow(new org.springframework.amqp.AmqpConnectException(new java.net.ConnectException("offline")))
            .when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        publisher.publish();
        verify(jdbc, never()).update(anyString(), any(Object.class));
    }
    @Test void unroutableMessageKeepsEventPendingEvenWhenAcknowledged() {
        doAnswer(call -> {
            var correlation = call.<CorrelationData>getArgument(3);
            correlation.setReturned(new org.springframework.amqp.core.ReturnedMessage(
                call.getArgument(2), 312, "NO_ROUTE", MessagingConfig.EXCHANGE, MessagingConfig.ROUTING_KEY));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        publisher.publish();
        verify(jdbc, never()).update(anyString(), any(Object.class));
    }
}
