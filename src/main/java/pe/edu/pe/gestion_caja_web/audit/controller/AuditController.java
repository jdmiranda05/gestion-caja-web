package pe.edu.pe.gestion_caja_web.audit.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pe.edu.pe.gestion_caja_web.audit.dto.AuditEventResponse;
import pe.edu.pe.gestion_caja_web.audit.dto.PageResponse;
import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.model.AuditCategory;
import pe.edu.pe.gestion_caja_web.audit.service.AuditService;

/**
 * Consulta del historial de cambios.
 * El historial completo es solo para ADMIN; el de un producto también lo ve el gerente.
 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<AuditEventResponse> search(
            @RequestParam(required = false) AuditCategory category,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return auditService.search(category, action, q, from, to, entityType, entityId, page, size);
    }

    @GetMapping("/products/{id}")
    public List<AuditEventResponse> productHistory(@PathVariable Long id) {
        return auditService.history("PRODUCT", id);
    }
}
