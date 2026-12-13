package cl.duoc.tickets.controller;

import cl.duoc.tickets.config.RabbitConfig;
import cl.duoc.tickets.dto.ConsumeResult;
import cl.duoc.tickets.service.TicketQueueConsumer;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/tickets/queue")
public class QueueController {

    private final TicketQueueConsumer consumer;

    public QueueController(TicketQueueConsumer consumer) {
        this.consumer = consumer;
    }

    /** Consume hasta {max} mensajes de la cola 1 y los guarda en la tabla TICKETS_COLA (Oracle). */
    @PostMapping("/consume")
    public ConsumeResult consume(@RequestParam(defaultValue = "50") int max) {
        return consumer.consume(Math.min(Math.max(max, 1), 500));
    }

    /** Cantidad de mensajes pendientes en cola 1 y en cola 2 (errores). */
    @GetMapping("/status")
    public Map<String, Long> status() {
        return Map.of(
                RabbitConfig.QUEUE_1, consumer.messageCount(RabbitConfig.QUEUE_1),
                RabbitConfig.QUEUE_2, consumer.messageCount(RabbitConfig.QUEUE_2));
    }
}
