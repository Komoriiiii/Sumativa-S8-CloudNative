package cl.duoc.tickets.controller;

import cl.duoc.tickets.dto.*;
import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    /** Generar ticket. Header opcional X-Simulate-Queue-Failure: true  (solo demo de la cola 2). */
    @PostMapping
    public ResponseEntity<TicketCreatedResponse> create(
            @Valid @RequestBody TicketRequest request,
            @RequestHeader(value = "X-Simulate-Queue-Failure", defaultValue = "false") boolean simulateFailure,
            @AuthenticationPrincipal Jwt jwt) {
        String tokenUser = jwt.getClaimAsString("oid") != null ? jwt.getClaimAsString("oid") : jwt.getSubject();
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, tokenUser, simulateFailure));
    }

    /** Subir ticket a S3. */
    @PostMapping("/{id}/upload")
    public Ticket upload(@PathVariable Long id) {
        return service.uploadToS3(id);
    }

    /** Descargar tickets por usuario o evento (rol TICKET_DOWNLOADER). Devuelve un ZIP. */
    @GetMapping("/download")
    public ResponseEntity<byte[]> download(@RequestParam(required = false) String userId,
                                           @RequestParam(required = false) Long eventId) {
        byte[] zip = service.downloadZip(userId, eventId);
        String filename = eventId != null ? "tickets-evento-" + eventId + ".zip" : "tickets-usuario.zip";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }

    /** Modificar detalles del ticket. */
    @PutMapping("/{id}")
    public Ticket update(@PathVariable Long id, @Valid @RequestBody TicketUpdateRequest request) {
        return service.update(id, request);
    }

    /** Eliminar ticket específico. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Estadísticas de ventas y reservas por evento. */
    @GetMapping("/stats/{eventId}")
    public EventStats stats(@PathVariable Long eventId) {
        return service.stats(eventId);
    }
}
