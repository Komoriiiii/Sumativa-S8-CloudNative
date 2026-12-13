package cl.duoc.tickets.service;

import cl.duoc.tickets.config.RabbitConfig;
import cl.duoc.tickets.dto.TicketMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/** PRODUCTOR: envía el ticket a la cola 1; si falla, lo envía a la cola 2 (errores). */
@Service
public class TicketQueueProducer {

    private static final Logger log = LoggerFactory.getLogger(TicketQueueProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public TicketQueueProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /**
     * @param simulateFailure SOLO PARA DEMO: fuerza el fallo de la cola 1 para mostrar que el mensaje cae en la cola 2.
     * @return nombre de la cola donde quedó el mensaje
     */
    public String publish(TicketMessage message, boolean simulateFailure) {
        try {
            if (simulateFailure) {
                throw new AmqpException("Fallo simulado al publicar en la cola 1");
            }
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.RK_TICKET, message);
            log.info("Ticket {} enviado a {}", message.ticketId(), RabbitConfig.QUEUE_1);
            return RabbitConfig.QUEUE_1;
        } catch (AmqpException ex) {
            log.error("Fallo al enviar ticket {} a cola 1, se envía a cola 2: {}", message.ticketId(), ex.getMessage());
            rabbitTemplate.convertAndSend(RabbitConfig.DLX, RabbitConfig.RK_ERROR, message, m -> {
                m.getMessageProperties().setHeader("x-error-origin", "PRODUCER");
                m.getMessageProperties().setHeader("x-error-reason", String.valueOf(ex.getMessage()));
                return m;
            });
            return RabbitConfig.QUEUE_2;
        }
    }
}
