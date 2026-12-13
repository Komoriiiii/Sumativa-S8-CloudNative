package cl.duoc.tickets.dto;

import java.math.BigDecimal;

public record EventStats(
        Long eventId,
        long totalTickets,
        long reservedTickets,
        long soldTickets,
        BigDecimal salesAmount,
        BigDecimal reservedAmount) {
}
