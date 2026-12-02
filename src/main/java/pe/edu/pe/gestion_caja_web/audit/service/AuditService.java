package pe.edu.pe.gestion_caja_web.audit.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import pe.edu.pe.gestion_caja_web.audit.dto.AuditEventResponse;
import pe.edu.pe.gestion_caja_web.audit.dto.PageResponse;
import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.model.AuditCategory;
import pe.edu.pe.gestion_caja_web.audit.model.AuditEvent;
import pe.edu.pe.gestion_caja_web.audit.repository.AuditEventRepository;
import pe.edu.pe.gestion_caja_web.user.repository.UserRepository;

/**
 * Registra y consulta el historial de auditoría.
 * El autor se toma de la sesión autenticada y la IP de la solicitud HTTP en curso.
 */
@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final UserRepository userRepository;

    public AuditService(AuditEventRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    /**
     * Registra un evento dentro de la transacción actual (si la operación falla, el evento se descarta).
     */
    @Transactional
    public void record(AuditAction action, String entityType, Long entityId, String entityLabel,
            String oldValue, String newValue, String details) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = null;
        String role = null;
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            actor = auth.getName();
            role = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(a -> a.startsWith("ROLE_"))
                    .map(a -> a.substring(5))
                    .findFirst()
                    .orElse(null);
        }
        repository.save(new AuditEvent(actor, role, action, entityType, entityId, entityLabel,
                oldValue, newValue, details, clientIp()));
    }

    /**
     * Registra un evento con autor explícito en una transacción propia
     * (eventos de inicio de sesión, que ocurren antes de autenticar).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAs(String actor, String role, AuditAction action, String entityType, Long entityId,
            String entityLabel, String details) {
        repository.save(new AuditEvent(actor, role, action, entityType, entityId, entityLabel,
                null, null, details, clientIp()));
    }

    /** Nombre de usuario para etiquetar eventos que solo conocen el id. */
    public String userLabel(Long userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId).map(u -> u.getUsername()).orElse("Usuario #" + userId);
    }

    /**
     * Busca en el historial con filtros opcionales, del más reciente al más antiguo.
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> search(AuditCategory category, AuditAction action, String text,
            LocalDate from, LocalDate to, String entityType, Long entityId, int page, int size) {

        Specification<AuditEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (entityType != null && !entityType.isBlank()) {
                predicates.add(cb.equal(root.get("entityType"), entityType));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from.atStartOfDay()));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("occurredAt"), to.plusDays(1).atStartOfDay()));
            }
            if (text != null && !text.isBlank()) {
                String like = "%" + text.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("actorUsername"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("entityLabel"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("details"), "")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        int safeSize = Math.max(1, Math.min(size, 500));
        PageRequest pageable = PageRequest.of(Math.max(0, page), safeSize,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        return PageResponse.of(repository.findAll(spec, pageable).map(AuditEventResponse::from));
    }

    /** Últimos eventos de un registro concreto (por ejemplo, un producto). */
    @Transactional(readOnly = true)
    public List<AuditEventResponse> history(String entityType, Long entityId) {
        return repository.findTop50ByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc(entityType, entityId)
                .stream().map(AuditEventResponse::from).toList();
    }

    private String clientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String remote = request.getRemoteAddr();
        // Normaliza la dirección local IPv6 para que el historial sea legible.
        return "0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote) ? "127.0.0.1" : remote;
    }
}
