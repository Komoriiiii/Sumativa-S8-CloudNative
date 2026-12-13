package cl.duoc.tickets.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topología RabbitMQ:
 *
 *   Producer --(tickets.exchange, ticket.created)--> [tickets.queue1]  cola principal
 *                                                        |  (mensaje rechazado / no procesable)
 *                                                        v  dead-letter
 *   Producer (si falla cola 1) --(tickets.dlx, ticket.error)--> [tickets.queue2]  cola de errores
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "tickets.exchange";
    public static final String DLX = "tickets.dlx";
    public static final String QUEUE_1 = "tickets.queue1";
    public static final String QUEUE_2 = "tickets.queue2";
    public static final String RK_TICKET = "ticket.created";
    public static final String RK_ERROR = "ticket.error";

    @Bean
    DirectExchange ticketsExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange ticketsDlx() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    Queue queue1() {
        return QueueBuilder.durable(QUEUE_1)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", RK_ERROR)
                .build();
    }

    @Bean
    Queue queue2() {
        return QueueBuilder.durable(QUEUE_2).build();
    }

    @Bean
    Binding queue1Binding() {
        return BindingBuilder.bind(queue1()).to(ticketsExchange()).with(RK_TICKET);
    }

    @Bean
    Binding queue2Binding() {
        return BindingBuilder.bind(queue2()).to(ticketsDlx()).with(RK_ERROR);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
