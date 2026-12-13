package cl.duoc.tickets.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Tabla NUEVA: aquí se guardan los mensajes consumidos desde la cola 1. */
@Entity
@Table(name = "TICKETS_COLA", uniqueConstraints = @UniqueConstraint(name = "UQ_TICKETS_COLA_TICKET", columnNames = "TICKET_ID"))
@Getter @Setter @NoArgsConstructor
public class TicketCola {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "TICKET_ID", nullable = false)
    private Long ticketId;

    @Column(name = "EVENT_ID", nullable = false)
    private Long eventId;

    @Column(name = "EVENT_NAME", nullable = false, length = 150)
    private String eventName;

    @Column(name = "USER_ID", nullable = false, length = 100)
    private String userId;

    @Column(name = "USER_EMAIL", length = 150)
    private String userEmail;

    @Column(name = "SEAT_CODE", length = 30)
    private String seatCode;

    @Column(name = "PRICE", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 20)
    private TicketStatus status;

    @Column(name = "MESSAGE_CREATED_AT")
    private LocalDateTime messageCreatedAt;

    @Column(name = "PROCESSED_AT", nullable = false)
    private LocalDateTime processedAt;
}
