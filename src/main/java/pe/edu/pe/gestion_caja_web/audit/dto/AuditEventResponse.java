package pe.edu.pe.gestion_caja_web.audit.dto;

import java.time.LocalDateTime;

import pe.edu.pe.gestion_caja_web.audit.model.AuditEvent;

/**
 * Evento del historial tal como lo muestra el panel.
 */
public record AuditEventResponse(
        Long id,
        LocalDateTime occurredAt,
        String actorUsername,
        String actorRole,
        String category,
        String action,
        String actionLabel,
        String entityType,
        Long entityId,
        String entityLabel,
        String oldValue,
        String newValue,
        String details,
        String ipAddress) {

    public static AuditEventResponse from(AuditEvent event) {
        return new AuditEventResponse(
                event.getId(),
                event.getOccurredAt(),
                event.getActorUsername(),
                event.getActorRole(),
                event.getCategory().name(),
                event.getAction().name(),
                event.getAction().getLabel(),
                event.getEntityType(),
                event.getEntityId(),
                event.getEntityLabel(),
                event.getOldValue(),
                event.getNewValue(),
                event.getDetails(),
                event.getIpAddress());
    }
}
