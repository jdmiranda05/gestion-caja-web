package pe.edu.pe.gestion_caja_web.user.dto;

import java.time.LocalDateTime;

import pe.edu.pe.gestion_caja_web.user.model.Role;
import pe.edu.pe.gestion_caja_web.user.model.User;

/**
 * Representa los datos públicos de un usuario.
 */
public class UserResponse {

    private final Long id;
    private final String username;
    private final String email;
    private final Role role;
    private final boolean active;
    private final LocalDateTime lastLoginAt;
    private final LocalDateTime lockedUntil;

    /**
     * Construye una respuesta sin exponer la contraseña del usuario.
     */
    public UserResponse(Long id, String username, String email, Role role) {
        this(id, username, email, role, true);
    }

    /**
     * Construye una respuesta incluyendo el estado de la cuenta.
     */
    public UserResponse(Long id, String username, String email, Role role, boolean active) {
        this(id, username, email, role, active, null, null);
    }

    /**
     * Construye una respuesta con los datos de seguridad de la cuenta.
     */
    public UserResponse(Long id, String username, String email, Role role, boolean active,
            LocalDateTime lastLoginAt, LocalDateTime lockedUntil) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.role = role;
        this.active = active;
        this.lastLoginAt = lastLoginAt;
        this.lockedUntil = lockedUntil;
    }

    /**
     * Obtiene el identificador del usuario.
     */
    public Long getId() {
        return id;
    }

    /**
     * Obtiene el nombre de usuario.
     */
    public String getUsername() {
        return username;
    }

    /**
     * Obtiene el correo electrónico.
     */
    public String getEmail() {
        return email;
    }

    /**
     * Obtiene el rol asignado por el servidor.
     */
    public Role getRole() {
        return role;
    }

    /**
     * Indica si la cuenta está activa.
     */
    public boolean isActive() {
        return active;
    }

    /** Fecha del último inicio de sesión correcto. */
    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    /** Fin del bloqueo temporal; nulo si la cuenta no está bloqueada. */
    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    /**
     * Convierte una entidad de usuario en una respuesta pública.
     */
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getLastLoginAt(),
                user.isLocked() ? user.getLockedUntil() : null
        );
    }
}