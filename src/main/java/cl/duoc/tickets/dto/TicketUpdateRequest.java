package cl.duoc.tickets.dto;

import cl.duoc.tickets.model.TicketStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Todos los campos son opcionales: solo se modifican los que vengan informados. */
public record TicketUpdateRequest(
        @Size(max = 150) String eventName,
        @Size(max = 30) String seatCode,
        @DecimalMin("0.0") BigDecimal price,
        TicketStatus status,
        @Email String userEmail) {
}
