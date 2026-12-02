package pe.edu.pe.gestion_caja_web.product.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.service.AuditService;
import pe.edu.pe.gestion_caja_web.product.dto.ProductRequest;
import pe.edu.pe.gestion_caja_web.product.model.Product;
import pe.edu.pe.gestion_caja_web.product.repository.ProductRepository;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /** Historial de cambios; opcional para que las pruebas unitarias no lo necesiten. */
    private AuditService auditService;

    @Autowired(required = false)
    public void setAuditService(AuditService auditService) {
        this.auditService = auditService;
    }

    private void audit(AuditAction action, Product product, String oldValue, String newValue, String details) {
        if (auditService != null) {
            auditService.record(action, "PRODUCT", product.getId(), product.getName(), oldValue, newValue, details);
        }
    }

    private static String money(BigDecimal value) {
        return value == null ? null : "S/ " + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public List<Product> findForSale() {
        return productRepository.findByActiveTrueOrderByNameAsc();
    }
    /**
 * Consulta los productos retirados.
 */
@Transactional(readOnly = true)
public List<Product> findInactive() {
    return productRepository.findByActiveFalseOrderByNameAsc();
}

/**
 * Restaura un producto retirado sin crear un registro nuevo.
 */
@Transactional
public Product restore(Long id) {
    Product product = productRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Producto no encontrado"
            ));

    if (Boolean.TRUE.equals(product.getActive())) {
        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "El producto ya se encuentra activo"
        );
    }

    product.setActive(true);

    Product saved = productRepository.save(product);
    audit(AuditAction.PRODUCT_RESTORED, saved, "Retirado", "Activo", null);
    return saved;
}

    @Transactional
    public Product create(ProductRequest request) {
        validate(request);
        Product saved = productRepository.save(new Product(
                request.name(), request.category(), request.price(), request.stock()));
        audit(AuditAction.PRODUCT_CREATED, saved, null, money(saved.getPrice()),
                saved.getCategory() + " · stock inicial " + saved.getStock());
        return saved;
    }

    @Transactional
    public Product update(Long id, ProductRequest request) {
        validate(request);
        Product product = getById(id);
        String oldName = product.getName();
        String oldCategory = product.getCategory();
        BigDecimal oldPrice = product.getPrice();
        Integer oldStock = product.getStock();

        product.setName(request.name());
        product.setCategory(request.category());
        product.setPrice(request.price());
        product.setStock(request.stock());
        Product saved = productRepository.save(product);

        if (oldPrice == null || oldPrice.compareTo(saved.getPrice()) != 0) {
            audit(AuditAction.PRODUCT_PRICE_CHANGED, saved, money(oldPrice), money(saved.getPrice()), null);
        }
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(oldName, saved.getName())) {
            changes.add("nombre: " + oldName + " → " + saved.getName());
        }
        if (!Objects.equals(oldCategory, saved.getCategory())) {
            changes.add("categoría: " + oldCategory + " → " + saved.getCategory());
        }
        if (!Objects.equals(oldStock, saved.getStock())) {
            changes.add("stock: " + oldStock + " → " + saved.getStock());
        }
        if (!changes.isEmpty()) {
            audit(AuditAction.PRODUCT_UPDATED, saved, null, null, String.join(" · ", changes));
        }
        return saved;
    }
    @Transactional
    public void delete(Long id) {
        Product product = getById(id);
        product.setActive(false);
        productRepository.save(product);
        audit(AuditAction.PRODUCT_RETIRED, product, "Activo", "Retirado", null);
    }

    public List<Product> search(String text, String category) {
        return productRepository.searchActive(blankToNull(text), blankToNull(category));
    }

    public List<Product> lowStock(Integer limit) {
        return productRepository.findLowStock(limit == null || limit < 0 ? 5 : limit);
    }

    /**
     * Repone stock dentro de una transacción; si el producto no existe se revierte todo.
     */
    @Transactional
    public Product restock(Long id, Integer units) {
        if (units == null || units < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las unidades deben ser mayores que cero");
        }
        Integer before = productRepository.findById(id).map(Product::getStock).orElse(null);
        if (productRepository.addStock(id, units) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado");
        }
        Product updated = getById(id);
        audit(AuditAction.PRODUCT_STOCK_ADDED, updated, String.valueOf(before), String.valueOf(updated.getStock()),
                "+" + units + " unidades");
        return updated;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public Product getById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado"));
    }

    private void validate(ProductRequest request) {
        if (request.name() == null || request.name().isBlank()
                || request.price() == null || request.price().signum() < 0
                || request.stock() == null || request.stock() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Nombre, precio y stock deben tener valores validos");
        }
    }
}
