package pe.edu.pe.gestion_caja_web.audit.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Página de resultados con un formato JSON estable para el frontend.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
