package pe.edu.pe.gestion_caja_web.audit.model;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Evento del historial de auditoría. Es inmutable: solo se crea, nunca se edita ni se borra.
 */
@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime occurredAt;
    private String actorUsername;
    private String actorRole;

    @Enumerated(EnumType.STRING)
    private AuditCategory category;

    @Enumerated(EnumType.STRING)
    private AuditAction action;

    private String entityType;
    private Long entityId;
    private String entityLabel;
    private String oldValue;
    private String newValue;
    private String details;
    private String ipAddress;

    protected AuditEvent() {
    }

    public AuditEvent(String actorUsername, String actorRole, AuditAction action,
            String entityType, Long entityId, String entityLabel,
            String oldValue, String newValue, String details, String ipAddress) {
        this.occurredAt = LocalDateTime.now();
        this.actorUsername = cut(actorUsername, 60);
        this.actorRole = cut(actorRole, 20);
        this.action = action;
        this.category = action.getCategory();
        this.entityType = cut(entityType, 30);
        this.entityId = entityId;
        this.entityLabel = cut(entityLabel, 160);
        this.oldValue = cut(oldValue, 255);
        this.newValue = cut(newValue, 255);
        this.details = cut(details, 500);
        this.ipAddress = cut(ipAddress, 64);
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public Long getId() { return id; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public String getActorUsername() { return actorUsername; }
    public String getActorRole() { return actorRole; }
    public AuditCategory getCategory() { return category; }
    public AuditAction getAction() { return action; }
    public String getEntityType() { return entityType; }
    public Long getEntityId() { return entityId; }
    public String getEntityLabel() { return entityLabel; }
    public String getOldValue() { return oldValue; }
    public String getNewValue() { return newValue; }
    public String getDetails() { return details; }
    public String getIpAddress() { return ipAddress; }
}
