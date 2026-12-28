package co.novatec.applications.infrastructure;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.*;
@Configuration
public class MessagingConfig {
    public static final String EXCHANGE = "products.events";
    public static final String ROUTING_KEY = "product.deactivated.v1";
    public static final String QUEUE = "applications.product-deactivated";
    @Bean
    Declarables topology() {
        var exchange = new DirectExchange(EXCHANGE, true, false);
        var deadExchange = new DirectExchange("products.dead", true, false);
        var queue = QueueBuilder.durable(QUEUE).deadLetterExchange("products.dead")
            .deadLetterRoutingKey("failed").build();
        var deadQueue = QueueBuilder.durable(QUEUE + ".dlq").build();
        return new Declarables(exchange, deadExchange, queue, deadQueue,
            BindingBuilder.bind(queue).to(exchange).with(ROUTING_KEY),
            BindingBuilder.bind(deadQueue).to(deadExchange).with("failed"));
    }
    @Bean Jackson2JsonMessageConverter jsonConverter() { return new Jackson2JsonMessageConverter(); }
}
