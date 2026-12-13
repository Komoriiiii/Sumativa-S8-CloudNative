package cl.duoc.tickets.repository;

import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.model.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByUserId(String userId);

    List<Ticket> findByEventId(Long eventId);

    long countByEventIdAndStatus(Long eventId, TicketStatus status);

    @Query("select coalesce(sum(t.price), 0) from Ticket t where t.eventId = :eventId and t.status = :status")
    BigDecimal sumPriceByEventIdAndStatus(@Param("eventId") Long eventId, @Param("status") TicketStatus status);
}
