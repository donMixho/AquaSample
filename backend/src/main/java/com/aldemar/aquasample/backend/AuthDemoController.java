package com.aldemar.aquasample.backend;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Emite JWT HS256 locales para probar Swagger sin conexión a Firebase (defensa offline). */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Token local de demostración")
public class AuthDemoController {
    static final Set<String> ROLES = Set.of("OPERATOR", "SUPERVISOR", "ANALYST", "ADMIN");
    private final JwtEncoder encoder;
    private final boolean enabled;

    public record TokenRequest(@NotBlank String username, @NotBlank String role) {}

    public AuthDemoController(JwtEncoder encoder, @Value("${aquasample.auth.demo-enabled:false}") boolean enabled) {
        this.encoder = encoder;
        this.enabled = enabled;
    }

    @Operation(summary = "Genera un JWT local (roles: OPERATOR, SUPERVISOR, ANALYST, ADMIN)")
    @SecurityRequirements
    @PostMapping("/token")
    public Map<String, String> token(@Valid @RequestBody TokenRequest req) {
        if (!enabled) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String role = req.role().trim().toUpperCase();
        if (!ROLES.contains(role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol inválido: " + req.role());
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ApiSecurity.LOCAL_ISSUER).subject(req.username())
            .issuedAt(now).expiresAt(now.plusSeconds(8 * 3600)).claim("role", role).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return Map.of("token", token, "role", role);
    }
}
