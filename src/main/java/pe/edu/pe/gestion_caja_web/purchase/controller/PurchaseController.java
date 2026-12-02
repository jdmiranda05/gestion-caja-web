package pe.edu.pe.gestion_caja_web.purchase.controller;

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
import pe.edu.pe.gestion_caja_web.purchase.dto.PurchaseRequest;
import pe.edu.pe.gestion_caja_web.purchase.dto.PurchaseResponse;
import pe.edu.pe.gestion_caja_web.purchase.service.PurchaseService;

/**
 * Expone los endpoints para registrar compras y consultar pedidos del cliente autenticado.
 */
@RestController
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;

    /**
     * Inicializa el controlador con el servicio encargado de procesar las compras.
     */
    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    private AuditService auditService;

    @Autowired(required = false)
    public void setAuditService(AuditService auditService) {
        this.auditService = auditService;
    }


    /**
     * Registra la compra del cliente que inició sesión.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse placeOrder(
            @Valid @RequestBody PurchaseRequest request,
            Authentication authentication) {
        PurchaseResponse order = purchaseService.placeOrder(authentication.getName(), request);
        if (order != null && auditService != null) {
            auditService.record(AuditAction.PURCHASE_PLACED, "ORDER", order.id(), "Pedido #" + order.id(),
                    null, "S/ " + order.total(), order.items().size() + " producto(s)");
        }
        return order;
    }

    /**
     * Devuelve únicamente los pedidos del cliente que inició sesión.
     */
    @GetMapping("/my-orders")
    public List<PurchaseResponse> findMyOrders(Authentication authentication) {
        return purchaseService.findMyOrders(authentication.getName());
    }
}