package com.aldemar.aquasample.backend;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Gestión de cuentas y roles. El rol guardado aquí manda sobre el del token (ver ApiSecurity). */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Cuentas y roles (gestión del Administrador)")
public class UserAccountController {
    static final Set<String> ROLES = Set.of("OPERATOR", "SUPERVISOR", "ANALYST", "ADMIN");
    private final UserAccountRepository repo;

    public UserAccountController(UserAccountRepository repo) { this.repo = repo; }

    @Operation(summary = "Cuenta y rol del usuario autenticado (la app lo consulta al iniciar sesión)")
    @GetMapping("/me")
    public UserAccountDto me(Authentication auth) {
        String email = currentEmail(auth);
        if (email != null) {
            var account = repo.findByEmailIgnoreCase(email);
            if (account.isPresent()) return UserAccountDto.from(account.get());
        }
        String role = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_")).map(a -> a.substring(5)).filter(ROLES::contains)
                .findFirst().orElse("OPERATOR");
        return new UserAccountDto(email == null ? auth.getName() : email, null, role, true);
    }

    @Operation(summary = "Lista las cuentas (ADMIN)")
    @GetMapping
    public List<UserAccountDto> list() {
        return repo.findAllByOrderByEmailAsc().stream().map(UserAccountDto::from).toList();
    }

    @Operation(summary = "Crea o actualiza una cuenta: rol y estado (ADMIN)",
            description = "400 si el rol es inválido, si el correo no coincide o si el administrador intenta quitarse su propio rol")
    @PutMapping("/{email}")
    public UserAccountDto save(@PathVariable String email, @Valid @RequestBody UserAccountDto dto, Authentication auth) {
        if (!email.trim().equalsIgnoreCase(dto.email().trim())) throw bad("El correo del cuerpo no coincide con la URL");
        String role = dto.role().trim().toUpperCase();
        if (!ROLES.contains(role)) throw bad("Rol inválido: " + dto.role());
        String me = currentEmail(auth);
        if (me != null && me.equalsIgnoreCase(email.trim()) && (!role.equals("ADMIN") || !dto.active()))
            throw bad("No puedes quitarte el rol de administrador ni desactivar tu propia cuenta");
        UserAccount account = repo.findByEmailIgnoreCase(email.trim())
                .orElseGet(() -> new UserAccount(email, null, "OPERATOR", true));
        if (dto.displayName() != null && !dto.displayName().isBlank()) account.setDisplayName(dto.displayName().trim());
        account.setRole(role);
        account.setActive(dto.active());
        return UserAccountDto.from(repo.save(account));
    }

    /** Correo de la sesión: claim email (Firebase) o usuario con forma de correo (JWT local y pruebas). */
    static String currentEmail(Authentication auth) {
        if (auth == null) return null;
        if (auth instanceof JwtAuthenticationToken jwt) return ApiSecurity.emailOf(jwt.getToken());
        String name = auth.getName();
        return name != null && name.contains("@") ? name.trim().toLowerCase() : null;
    }

    private static ResponseStatusException bad(String msg) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg); }
}
