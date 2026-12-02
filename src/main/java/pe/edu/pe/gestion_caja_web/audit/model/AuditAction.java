package pe.edu.pe.gestion_caja_web.audit.model;

/**
 * Acciones que quedan registradas en el historial, con su categoría y una
 * descripción legible para el panel.
 */
public enum AuditAction {

    // Seguridad
    LOGIN_SUCCESS(AuditCategory.SECURITY, "Inicio de sesión"),
    LOGIN_FAILED(AuditCategory.SECURITY, "Intento de sesión fallido"),
    ACCOUNT_LOCKED(AuditCategory.SECURITY, "Cuenta bloqueada por intentos fallidos"),
    ACCOUNT_UNLOCKED(AuditCategory.SECURITY, "Cuenta desbloqueada"),
    PASSWORD_CHANGED(AuditCategory.SECURITY, "Contraseña cambiada"),

    // Usuarios
    USER_REGISTERED(AuditCategory.USERS, "Cuenta registrada"),
    ROLE_CHANGED(AuditCategory.USERS, "Rol cambiado"),
    DEACTIVATION_REQUESTED(AuditCategory.USERS, "Desactivación solicitada"),
    DEACTIVATION_APPROVED(AuditCategory.USERS, "Desactivación aprobada"),
    DEACTIVATION_REJECTED(AuditCategory.USERS, "Desactivación rechazada"),
    USER_DEACTIVATED(AuditCategory.USERS, "Cuenta desactivada"),

    // Productos e inventario
    PRODUCT_CREATED(AuditCategory.PRODUCTS, "Producto creado"),
    PRODUCT_UPDATED(AuditCategory.PRODUCTS, "Producto editado"),
    PRODUCT_PRICE_CHANGED(AuditCategory.PRODUCTS, "Precio cambiado"),
    PRODUCT_STOCK_ADDED(AuditCategory.PRODUCTS, "Stock repuesto"),
    PRODUCT_RETIRED(AuditCategory.PRODUCTS, "Producto retirado"),
    PRODUCT_RESTORED(AuditCategory.PRODUCTS, "Producto restaurado"),

    // Ventas y compras
    SALE_REGISTERED(AuditCategory.SALES, "Venta en caja"),
    PURCHASE_PLACED(AuditCategory.SALES, "Compra en línea"),

    // Reclamos
    CLAIM_CREATED(AuditCategory.CLAIMS, "Reclamo registrado"),
    CLAIM_REVIEW_STARTED(AuditCategory.CLAIMS, "Reclamo en revisión"),
    CLAIM_RESOLVED(AuditCategory.CLAIMS, "Reclamo resuelto"),
    CLAIM_REJECTED(AuditCategory.CLAIMS, "Reclamo rechazado");

    private final AuditCategory category;
    private final String label;

    AuditAction(AuditCategory category, String label) {
        this.category = category;
        this.label = label;
    }

    public AuditCategory getCategory() {
        return category;
    }

    public String getLabel() {
        return label;
    }
}
