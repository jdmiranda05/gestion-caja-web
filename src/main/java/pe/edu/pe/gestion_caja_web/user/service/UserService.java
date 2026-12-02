package pe.edu.pe.gestion_caja_web.user.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.service.AuditService;
import pe.edu.pe.gestion_caja_web.user.dto.UserResponse;
import pe.edu.pe.gestion_caja_web.user.model.Role;
import pe.edu.pe.gestion_caja_web.user.model.User;
import pe.edu.pe.gestion_caja_web.user.repository.UserRepository;

/**
 * Gestiona las operaciones relacionadas con los usuarios.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    /**
     * Inicializa el servicio con el repositorio y el codificador de contraseñas.
     */
    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    /**
     * Registra un usuario nuevo con contraseña protegida y rol CUSTOMER.
     */
    @Transactional
    public User register(String username, String email, String rawPassword) {
        String normalizedUsername = username == null ? "" : username.trim();
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        String password = rawPassword == null ? "" : rawPassword;

        if (normalizedUsername.isBlank()) {
            throw new IllegalArgumentException("El nombre de usuario es obligatorio.");
        }

        if (normalizedEmail.isBlank() || !normalizedEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Ingresa un correo electrónico válido.");
        }

        if (password.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("El nombre de usuario ya está registrado.");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("El correo electrónico ya está registrado.");
        }

        String encodedPassword = passwordEncoder.encode(password);

        User user = new User(
                normalizedUsername,
                normalizedEmail,
                encodedPassword,
                Role.CUSTOMER
        );

        User saved = userRepository.save(user);
        auditService.record(AuditAction.USER_REGISTERED, "USER", saved.getId(), saved.getUsername(),
                null, Role.CUSTOMER.name(), saved.getEmail());
        return saved;
    }

    /**
     * Lista todos los usuarios sin exponer sus contraseñas.
     */
    public List<UserResponse> findAll() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    /**
     * Cambia el rol de un usuario existente.
     */
    @Transactional
    public UserResponse changeRole(Long id, Role role, String currentUsername) {
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El rol es obligatorio.");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Usuario no encontrado."));

        if (user.getUsername().equals(currentUsername)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "No puedes cambiar tu propio rol.");
        }

        Role previous = user.getRole();
        user.setRole(role);
        User saved = userRepository.save(user);
        if (previous != role) {
            auditService.record(AuditAction.ROLE_CHANGED, "USER", saved.getId(), saved.getUsername(),
                    previous.name(), role.name(), null);
        }
        return UserResponse.from(saved);
    }

    /**
     * Cambia la contraseña del usuario autenticado verificando la actual.
     * Los tokens emitidos antes del cambio dejan de ser válidos.
     */
    @Transactional
    public void changePassword(String username, String currentPassword, String newPassword) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión no válida."));

        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es correcta.");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe tener al menos 8 caracteres.");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe ser distinta de la actual.");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(LocalDateTime.now());
        userRepository.save(user);
        auditService.record(AuditAction.PASSWORD_CHANGED, "USER", user.getId(), user.getUsername(),
                null, null, "Las sesiones abiertas se cerraron");
    }

    /**
     * Quita el bloqueo temporal por intentos fallidos (solo ADMIN).
     */
    @Transactional
    public UserResponse unlock(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        User saved = userRepository.save(user);
        auditService.record(AuditAction.ACCOUNT_UNLOCKED, "USER", saved.getId(), saved.getUsername(),
                null, null, null);
        return UserResponse.from(saved);
    }
}