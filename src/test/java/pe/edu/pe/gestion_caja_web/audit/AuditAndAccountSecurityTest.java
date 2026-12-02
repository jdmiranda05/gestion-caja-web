package pe.edu.pe.gestion_caja_web.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.pe.gestion_caja_web.audit.model.AuditAction;
import pe.edu.pe.gestion_caja_web.audit.model.AuditEvent;
import pe.edu.pe.gestion_caja_web.audit.repository.AuditEventRepository;
import pe.edu.pe.gestion_caja_web.user.model.Role;
import pe.edu.pe.gestion_caja_web.user.model.User;
import pe.edu.pe.gestion_caja_web.user.repository.UserRepository;
import pe.edu.pe.gestion_caja_web.user.security.JwtService;

/**
 * Historial de auditoría, bloqueo por intentos fallidos y cambio de contraseña.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuditAndAccountSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditEventRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User user(String username, Role role, String rawPassword) {
        return userRepository.findByUsername(username).orElseGet(() -> userRepository.saveAndFlush(
                new User(username, username + "@example.com", passwordEncoder.encode(rawPassword), role)));
    }

    private String bearer(String username, Role role) {
        user(username, role, "Password123!");
        return "Bearer " + jwtService.generateToken(username, role);
    }

    private String login(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private List<AuditEvent> events(AuditAction action) {
        return auditRepository.findAll().stream().filter(e -> e.getAction() == action).toList();
    }

    @Test
    void cincoIntentosFallidosBloqueanLaCuentaYElAdminLaDesbloquea() throws Exception {
        User target = user("cliente_lock", Role.CUSTOMER, "Correcta2026!");

        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                    .content(login("cliente_lock", "mala" + i)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(login("cliente_lock", "mala5")))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.status").value(423));

        // Bloqueada: ni siquiera la contraseña correcta funciona.
        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(login("cliente_lock", "Correcta2026!")))
                .andExpect(status().isLocked());

        assertThat(events(AuditAction.LOGIN_FAILED)).hasSizeGreaterThanOrEqualTo(5);
        assertThat(events(AuditAction.ACCOUNT_LOCKED)).isNotEmpty();

        mockMvc.perform(post("/api/users/" + target.getId() + "/unlock")
                .header(HttpHeaders.AUTHORIZATION, bearer("admin_unlock", Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedUntil").doesNotExist());

        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(login("cliente_lock", "Correcta2026!")))
                .andExpect(status().isOk());
        assertThat(events(AuditAction.LOGIN_SUCCESS)).isNotEmpty();
        assertThat(events(AuditAction.ACCOUNT_UNLOCKED)).isNotEmpty();
    }

    @Test
    void cambioDeRolQuedaEnElHistorialConValorAnteriorYNuevo() throws Exception {
        User target = user("cliente_promovido", Role.CUSTOMER, "Password123!");

        mockMvc.perform(put("/api/users/" + target.getId() + "/role")
                .header(HttpHeaders.AUTHORIZATION, bearer("admin_roles", Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk());

        AuditEvent event = events(AuditAction.ROLE_CHANGED).getFirst();
        assertThat(event.getEntityLabel()).isEqualTo("cliente_promovido");
        assertThat(event.getOldValue()).isEqualTo("CUSTOMER");
        assertThat(event.getNewValue()).isEqualTo("MANAGER");
        assertThat(event.getActorUsername()).isEqualTo("admin_roles");
        assertThat(event.getActorRole()).isEqualTo("ADMIN");
    }

    @Test
    void cambioDePrecioYReposicionQuedanEnElHistorialDelProducto() throws Exception {
        String token = bearer("gerente_hist", Role.MANAGER);
        String body = mockMvc.perform(post("/api/products").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Cafe molido\",\"category\":\"Abarrotes\",\"price\":12.00,\"stock\":5}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":(\\d+).*", "$1");

        mockMvc.perform(put("/api/products/" + id).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Cafe molido\",\"category\":\"Abarrotes\",\"price\":13.50,\"stock\":5}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/products/" + id + "/stock").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"units\":12}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/audit/products/" + id).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("PRODUCT_STOCK_ADDED"))
                .andExpect(jsonPath("$[0].oldValue").value("5"))
                .andExpect(jsonPath("$[0].newValue").value("17"))
                .andExpect(jsonPath("$[1].action").value("PRODUCT_PRICE_CHANGED"))
                .andExpect(jsonPath("$[1].oldValue").value("S/ 12.00"))
                .andExpect(jsonPath("$[1].newValue").value("S/ 13.50"))
                .andExpect(jsonPath("$[2].action").value("PRODUCT_CREATED"));
    }

    @Test
    void historialCompletoSoloParaAdmin() throws Exception {
        mockMvc.perform(get("/api/audit").header(HttpHeaders.AUTHORIZATION, bearer("gerente_audit", Role.MANAGER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/audit").header(HttpHeaders.AUTHORIZATION, bearer("cliente_audit", Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/audit?category=USERS&size=10")
                .header(HttpHeaders.AUTHORIZATION, bearer("admin_audit", Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    void cambioDeContrasenaValidaLaActualEInvalidaLosTokensAnteriores() throws Exception {
        user("cliente_clave", Role.CUSTOMER, "Original2026!");
        String token = "Bearer " + jwtService.generateToken("cliente_clave", Role.CUSTOMER);

        mockMvc.perform(put("/api/users/me/password").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"equivocada\",\"newPassword\":\"Nueva2026!!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La contraseña actual no es correcta."));

        // El token anterior debe emitirse al menos un segundo antes del cambio.
        Thread.sleep(1100);
        mockMvc.perform(put("/api/users/me/password").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"Original2026!\",\"newPassword\":\"Nueva2026!!\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(login("cliente_clave", "Nueva2026!!")))
                .andExpect(status().isOk());
        assertThat(events(AuditAction.PASSWORD_CHANGED)).isNotEmpty();
    }
}
