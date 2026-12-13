package cl.duoc.tickets.dto;

import cl.duoc.tickets.model.TicketStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record TicketRequest(
        @NotNull Long eventId,
        @NotBlank @Size(max = 150) String eventName,
        /** Si viene vacío se usa el usuario del token (claim oid/sub). */
        @Size(max = 100) String userId,
        @Email String userEmail,
        @NotBlank @Size(max = 30) String seatCode,
        @NotNull @DecimalMin("0.0") BigDecimal price,
        TicketStatus status) {
}
