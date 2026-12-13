package cl.duoc.tickets.service;

import cl.duoc.tickets.config.RabbitConfig;
import cl.duoc.tickets.dto.ConsumeResult;
import cl.duoc.tickets.dto.TicketMessage;
import cl.duoc.tickets.model.TicketCola;
import cl.duoc.tickets.repository.TicketColaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.GetResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CONSUMIDOR (bajo demanda, vía endpoint): lee mensajes de la cola 1 y los guarda en la tabla TICKETS_COLA.
 * - Éxito  -> basicAck (el mensaje sale de la cola 1)
 * - Error  -> basicNack(requeue=false) -> RabbitMQ lo mueve a la cola 2 por el dead-letter exchange
 */
@Service
public class TicketQueueConsumer {

    private static final Logger log = LoggerFactory.getLogger(TicketQueueConsumer.class);

    private final RabbitTemplate rabbitTemplate;
    private final TicketColaRepository repository;
    private final ObjectMapper objectMapper;

    public TicketQueueConsumer(RabbitTemplate rabbitTemplate, TicketColaRepository repository, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public ConsumeResult consume(int max) {
        AtomicInteger processed = new AtomicInteger();
        AtomicInteger duplicated = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        for (int i = 0; i < max; i++) {
            Boolean gotMessage = rabbitTemplate.execute(channel -> {
                GetResponse response = channel.basicGet(RabbitConfig.QUEUE_1, false);
                if (response == null) {
                    return false; // cola vacía
                }
                long tag = response.getEnvelope().getDeliveryTag();
                try {
                    TicketMessage msg = objectMapper.readValue(response.getBody(), TicketMessage.class);
                    if (repository.existsByTicketId(msg.ticketId())) {
                        duplicated.incrementAndGet();
                    } else {
                        repository.save(toEntity(msg));
                        processed.incrementAndGet();
                    }
                    channel.basicAck(tag, false);
                } catch (Exception ex) {
                    log.error("No se pudo procesar mensaje, va a cola 2: {}", ex.getMessage());
                    channel.basicNack(tag, false, false);
                    failed.incrementAndGet();
                }
                return true;
            });
            if (!Boolean.TRUE.equals(gotMessage)) break;
        }
        return new ConsumeResult(processed.get(), duplicated.get(), failed.get(), messageCount(RabbitConfig.QUEUE_1));
    }

    public long messageCount(String queue) {
        Long count = rabbitTemplate.execute(channel -> channel.messageCount(queue));
        return count == null ? 0 : count;
    }

    private TicketCola toEntity(TicketMessage m) {
        TicketCola e = new TicketCola();
        e.setTicketId(m.ticketId());
        e.setEventId(m.eventId());
        e.setEventName(m.eventName());
        e.setUserId(m.userId());
        e.setUserEmail(m.userEmail());
        e.setSeatCode(m.seatCode());
        e.setPrice(m.price());
        e.setStatus(m.status());
        e.setMessageCreatedAt(m.createdAt());
        e.setProcessedAt(LocalDateTime.now());
        return e;
    }
}
