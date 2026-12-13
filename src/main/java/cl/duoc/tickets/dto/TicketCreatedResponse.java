package cl.duoc.tickets.dto;

import cl.duoc.tickets.model.Ticket;

/** @param queue cola a la que fue enviado el mensaje: tickets.queue1 (OK) o tickets.queue2 (falló la cola 1) */
public record TicketCreatedResponse(Ticket ticket, String queue) {
}
