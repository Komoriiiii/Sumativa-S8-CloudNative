package cl.duoc.tickets.dto;

import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.model.TicketStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Mensaje que viaja por RabbitMQ (cola 1 / cola 2) en formato JSON. */
public record TicketMessage(
        Long ticketId,
        Long eventId,
        String eventName,
        String userId,
        String userEmail,
        String seatCode,
        BigDecimal price,
        TicketStatus status,
        LocalDateTime createdAt) {

    public static TicketMessage from(Ticket t) {
        return new TicketMessage(t.getId(), t.getEventId(), t.getEventName(), t.getUserId(),
                t.getUserEmail(), t.getSeatCode(), t.getPrice(), t.getStatus(), t.getCreatedAt());
    }
}
