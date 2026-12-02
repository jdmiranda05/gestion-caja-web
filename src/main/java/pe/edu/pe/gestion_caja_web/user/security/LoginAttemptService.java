package pe.edu.pe.gestion_caja_web.user.security;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.service.AuditService;
import pe.edu.pe.gestion_caja_web.user.model.User;
import pe.edu.pe.gestion_caja_web.user.repository.UserRepository;

/**
 * Protege el inicio de sesión contra ataques de fuerza bruta:
 * tras N intentos fallidos seguidos la cuenta se bloquea durante unos minutos.
 * Todos los intentos quedan en el historial de auditoría.
 */
@Service
public class LoginAttemptService {

    private final UserRepository userRepository;
    private final AuditService auditService;
    private final int maxAttempts;
    private final Duration lockDuration;

    public LoginAttemptService(
            UserRepository userRepository,
            AuditService auditService,
            @Value("${app.security.max-failed-logins:5}") int maxAttempts,
            @Value("${app.security.lock-minutes:15}") long lockMinutes) {
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.lockDuration = Duration.ofMinutes(Math.max(1, lockMinutes));
    }

    /**
     * Si la cuenta está bloqueada devuelve los minutos que faltan para desbloquearse.
     */
    @Transactional(readOnly = true)
    public Optional<Long> remainingLockMinutes(String username) {
        return userRepository.findByUsername(username)
                .filter(User::isLocked)
                .map(user -> Math.max(1, Duration.between(LocalDateTime.now(), user.getLockedUntil()).toMinutes() + 1));
    }

    /**
     * Registra un intento fallido. Devuelve true si este intento bloqueó la cuenta.
     */
    @Transactional
    public boolean onFailure(String username, String reason) {
        Optional<User> found = userRepository.findByUsername(username);
        if (found.isEmpty()) {
            auditService.recordAs(username, null, AuditAction.LOGIN_FAILED, "USER", null, username,
                    "Usuario inexistente");
            return false;
        }

        User user = found.get();
        int attempts = user.getFailedLoginAttempts() + 1;
        boolean locked = attempts >= maxAttempts;
        if (locked) {
            user.setLockedUntil(LocalDateTime.now().plus(lockDuration));
            user.setFailedLoginAttempts(0);
        } else {
            user.setFailedLoginAttempts(attempts);
        }
        userRepository.save(user);

        String role = user.getRole().name();
        auditService.recordAs(username, role, AuditAction.LOGIN_FAILED, "USER", user.getId(), username,
                reason + " (intento " + attempts + " de " + maxAttempts + ")");
        if (locked) {
            auditService.recordAs(username, role, AuditAction.ACCOUNT_LOCKED, "USER", user.getId(), username,
                    "Bloqueada " + lockDuration.toMinutes() + " minutos");
        }
        return locked;
    }

    /** Reinicia el contador y guarda la fecha del último acceso. */
    @Transactional
    public void onSuccess(String username) {
        userRepository.findByUsername(username).ifPresent(user -> {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user.setLastLoginAt(LocalDateTime.now());
            userRepository.save(user);
            auditService.recordAs(username, user.getRole().name(), AuditAction.LOGIN_SUCCESS, "USER",
                    user.getId(), username, null);
        });
    }

    public long lockMinutes() {
        return lockDuration.toMinutes();
    }
}
