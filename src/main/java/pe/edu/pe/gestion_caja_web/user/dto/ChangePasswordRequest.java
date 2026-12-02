package pe.edu.pe.gestion_caja_web.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cambio de contraseña del usuario autenticado.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Ingresa tu contraseña actual.")
        String currentPassword,

        @NotBlank(message = "Ingresa la nueva contraseña.")
        @Size(min = 8, max = 72, message = "La nueva contraseña debe tener entre 8 y 72 caracteres.")
        String newPassword) {
}
