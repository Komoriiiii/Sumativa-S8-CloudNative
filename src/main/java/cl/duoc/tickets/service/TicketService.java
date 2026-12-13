package cl.duoc.tickets.service;

import cl.duoc.tickets.dto.*;
import cl.duoc.tickets.exception.TicketNotFoundException;
import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.model.TicketStatus;
import cl.duoc.tickets.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class TicketService {

    private final TicketRepository repository;
    private final TicketQueueProducer producer;
    private final S3StorageService s3;

    public TicketService(TicketRepository repository, TicketQueueProducer producer, S3StorageService s3) {
        this.repository = repository;
        this.producer = producer;
        this.s3 = s3;
    }

    /** 1) Generar ticket: guarda en Oracle y envía el mensaje a la cola 1 (o a la cola 2 si falla). */
    public TicketCreatedResponse create(TicketRequest req, String tokenUserId, boolean simulateQueueFailure) {
        Ticket t = new Ticket();
        t.setEventId(req.eventId());
        t.setEventName(req.eventName());
        t.setUserId(req.userId() != null && !req.userId().isBlank() ? req.userId() : tokenUserId);
        t.setUserEmail(req.userEmail());
        t.setSeatCode(req.seatCode());
        t.setPrice(req.price());
        t.setStatus(req.status() != null ? req.status() : TicketStatus.RESERVADO);
        t = repository.save(t);

        String queue = producer.publish(TicketMessage.from(t), simulateQueueFailure);
        return new TicketCreatedResponse(t, queue);
    }

    /** 2) Subir ticket a S3 (genera el archivo del ticket y lo sube). */
    public Ticket uploadToS3(Long id) {
        Ticket t = find(id);
        t.setS3Key("tickets/event-%d/ticket-%d.txt".formatted(t.getEventId(), t.getId()));
        s3.upload(t.getS3Key(), render(t));
        return repository.save(t);
    }

    /** 3) Descargar tickets (ZIP) por usuario o por evento. Solo incluye los ya subidos a S3. */
    public byte[] downloadZip(String userId, Long eventId) {
        if ((userId == null || userId.isBlank()) == (eventId == null)) {
            throw new IllegalArgumentException("Debes indicar exactamente uno: userId o eventId");
        }
        List<Ticket> tickets = (eventId != null) ? repository.findByEventId(eventId) : repository.findByUserId(userId);
        List<Ticket> uploaded = tickets.stream().filter(t -> t.getS3Key() != null).toList();
        if (uploaded.isEmpty()) {
            throw new TicketNotFoundException("No hay tickets subidos a S3 para el criterio indicado");
        }
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(bos)) {
            for (Ticket t : uploaded) {
                zip.putNextEntry(new ZipEntry("ticket-" + t.getId() + ".txt"));
                zip.write(s3.download(t.getS3Key()));
                zip.closeEntry();
            }
            zip.finish();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 4) Modificar detalles del ticket. Si ya estaba en S3, se vuelve a subir actualizado. */
    public Ticket update(Long id, TicketUpdateRequest req) {
        Ticket t = find(id);
        if (req.eventName() != null) t.setEventName(req.eventName());
        if (req.seatCode() != null) t.setSeatCode(req.seatCode());
        if (req.price() != null) t.setPrice(req.price());
        if (req.status() != null) t.setStatus(req.status());
        if (req.userEmail() != null) t.setUserEmail(req.userEmail());
        t = repository.save(t);
        if (t.getS3Key() != null) s3.upload(t.getS3Key(), render(t));
        return t;
    }

    /** 5) Eliminar ticket (y su archivo en S3 si existe). */
    public void delete(Long id) {
        Ticket t = find(id);
        if (t.getS3Key() != null) s3.delete(t.getS3Key());
        repository.delete(t);
    }

    /** 6) Estadísticas de ventas y reservas por evento. */
    public EventStats stats(Long eventId) {
        long reserved = repository.countByEventIdAndStatus(eventId, TicketStatus.RESERVADO);
        long sold = repository.countByEventIdAndStatus(eventId, TicketStatus.VENDIDO);
        BigDecimal salesAmount = repository.sumPriceByEventIdAndStatus(eventId, TicketStatus.VENDIDO);
        BigDecimal reservedAmount = repository.sumPriceByEventIdAndStatus(eventId, TicketStatus.RESERVADO);
        return new EventStats(eventId, reserved + sold, reserved, sold, salesAmount, reservedAmount);
    }

    private Ticket find(Long id) {
        return repository.findById(id).orElseThrow(() -> new TicketNotFoundException("Ticket " + id + " no existe"));
    }

    private String render(Ticket t) {
        return """
                ===== TICKET DE EVENTO =====
                Ticket ID : %d
                Evento    : %s (id %d)
                Asiento   : %s
                Usuario   : %s
                Email     : %s
                Precio    : %s
                Estado    : %s
                Creado    : %s
                ============================
                """.formatted(t.getId(), t.getEventName(), t.getEventId(), t.getSeatCode(),
                t.getUserId(), t.getUserEmail(), t.getPrice(), t.getStatus(), t.getCreatedAt());
    }
}
