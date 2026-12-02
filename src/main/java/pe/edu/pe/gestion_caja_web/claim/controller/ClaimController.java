package pe.edu.pe.gestion_caja_web.claim.controller;

import jakarta.validation.Valid;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.service.AuditService;
import pe.edu.pe.gestion_caja_web.claim.dto.ClaimAuditResponse;
import pe.edu.pe.gestion_caja_web.claim.dto.ClaimRequest;
import pe.edu.pe.gestion_caja_web.claim.dto.ClaimResolutionRequest;
import pe.edu.pe.gestion_caja_web.claim.dto.ClaimResponse;
import pe.edu.pe.gestion_caja_web.claim.dto.StaffClaimResponse;
import pe.edu.pe.gestion_caja_web.claim.model.ClaimStatus;
import pe.edu.pe.gestion_caja_web.claim.service.ClaimService;

/**
 * Expone los endpoints para registrar y consultar reclamos propios.
 */
@RestController
@RequestMapping("/api/claims")
public class ClaimController {

    private final ClaimService claimService;

    /**
     * Inicializa el controlador con el servicio de reclamos.
     */
    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    private AuditService auditService;

    @Autowired(required = false)
    public void setAuditService(AuditService auditService) {
        this.auditService = auditService;
    }

    private void audit(AuditAction action, Long id, String label, String oldValue, String newValue, String details) {
        if (auditService != null) {
            auditService.record(action, "CLAIM", id, label, oldValue, newValue, details);
        }
    }


    /**
     * Registra un reclamo para el cliente que inició sesión.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClaimResponse createClaim(
            @Valid @RequestBody ClaimRequest request,
            Authentication authentication) {
        ClaimResponse claim = claimService.createClaim(authentication.getName(), request);
        audit(AuditAction.CLAIM_CREATED, claim.id(), "Reclamo #" + claim.id() + " · " + claim.productName(),
                null, claim.status().name(), claim.reason());
        return claim;
    }

    /**
     * Devuelve únicamente los reclamos del cliente autenticado.
     */
    @GetMapping("/my-claims")
    public List<ClaimResponse> findMyClaims(Authentication authentication) {
        return claimService.findMyClaims(authentication.getName());
    }
    /**
 * Permite al personal consultar reclamos y filtrarlos por estado.
 */
@GetMapping("/staff")
public List<StaffClaimResponse> findAllForStaff(
        @org.springframework.web.bind.annotation.RequestParam(required = false)
        ClaimStatus status) {

    return claimService.findAllForStaff(status);
}
/**
 * Permite al personal autorizado iniciar la revision de un reclamo.
 */
@PostMapping("/staff/{claimId}/review")
public StaffClaimResponse startReview(
        @org.springframework.web.bind.annotation.PathVariable Long claimId,
        Authentication authentication) {

    StaffClaimResponse claim = claimService.startReview(claimId, authentication.getName());
    audit(AuditAction.CLAIM_REVIEW_STARTED, claim.id(), claim.internalCode() + " · " + claim.productName(),
            "PENDING", claim.status().name(), null);
    return claim;
}
/**
 * Permite al personal resolver o rechazar un reclamo en revision.
 */
@PostMapping("/staff/{claimId}/resolve")
public StaffClaimResponse resolveClaim(
        @org.springframework.web.bind.annotation.PathVariable Long claimId,
        @Valid @RequestBody ClaimResolutionRequest request,
        Authentication authentication) {

    StaffClaimResponse claim = claimService.resolveClaim(
            claimId,
            authentication.getName(),
            request);
    audit(claim.status() == ClaimStatus.REJECTED ? AuditAction.CLAIM_REJECTED : AuditAction.CLAIM_RESOLVED,
            claim.id(), claim.internalCode() + " · " + claim.productName(), "IN_REVIEW", claim.status().name(),
            request.response());
    return claim;
}
/**
 * Consulta el historial de auditoria de un reclamo.
 * Disponible para MANAGER y ADMIN.
 */
@GetMapping("/staff/{claimId}/history")
public List<ClaimAuditResponse> findClaimHistory(
        @org.springframework.web.bind.annotation.PathVariable Long claimId) {

    return claimService.findClaimHistory(claimId);
}
}