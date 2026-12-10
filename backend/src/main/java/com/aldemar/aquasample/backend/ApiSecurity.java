package com.aldemar.aquasample.backend;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class ApiSecurity {
    static final String LOCAL_ISSUER = "aquasample-local";
    private static final Set<String> ROLES = Set.of("SUPERVISOR", "ANALYST", "ADMIN");

    private static SecretKey key(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(@Value("${aquasample.auth.demo-secret}") String secret) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(secret)));
    }

    /** Acepta JWT local HS256 (Swagger offline) o ID tokens de Firebase (app Android). */
    @Bean
    JwtDecoder jwtDecoder(@Value("${aquasample.firebase-project:aquasample-bc64b}") String project,
                          @Value("${aquasample.auth.demo-secret}") String secret) {
        var local = NimbusJwtDecoder.withSecretKey(key(secret)).macAlgorithm(MacAlgorithm.HS256).build();
        local.setJwtValidator(JwtValidators.createDefaultWithIssuer(LOCAL_ISSUER));
        var firebase = NimbusJwtDecoder.withJwkSetUri(
            "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com").build();
        OAuth2TokenValidator<Jwt> identity = jwt ->
            jwt.getAudience().contains(project) && jwt.getSubject() != null && !jwt.getSubject().isBlank()
                && jwt.getExpiresAt() != null && jwt.getIssuedAt() != null
                && !jwt.getIssuedAt().isAfter(java.time.Instant.now().plusSeconds(60))
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        firebase.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer("https://securetoken.google.com/" + project), identity));
        return token -> {
            try {
                return local.decode(token);
            } catch (JwtException e) {
                return firebase.decode(token);
            }
        };
    }

    /** Correo del token: claim email (Firebase) o subject con forma de correo (JWT local). */
    static String emailOf(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null && jwt.getSubject() != null && jwt.getSubject().contains("@")) email = jwt.getSubject();
        return email == null ? null : email.trim().toLowerCase();
    }

    @Bean
    SecurityFilterChain apiFilterChain(HttpSecurity http, UserAccountRepository users) throws Exception {
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                // Spring envía los 400/404/409 a /error; sin esto se convertían en 403 y la app no podía reintentar con PUT.
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/token").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/users/me").authenticated()
                .requestMatchers("/api/users/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/samples/**").hasAnyRole("OPERATOR", "SUPERVISOR", "ANALYST", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/samples/*/review").hasAnyRole("SUPERVISOR", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/samples/*/photo-metadata").hasAnyRole("OPERATOR", "SUPERVISOR", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/samples/*").hasAnyRole("SUPERVISOR", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/samples").hasAnyRole("OPERATOR", "SUPERVISOR", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/samples/*").hasAnyRole("OPERATOR", "SUPERVISOR", "ADMIN")
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                String claim = jwt.getClaimAsString("role");
                String role = ROLES.contains(claim) ? claim : "OPERATOR";
                // El rol asignado por el administrador manda; una cuenta desactivada no recibe permisos.
                String email = emailOf(jwt);
                if (email != null) {
                    var account = users.findByEmailIgnoreCase(email);
                    if (account.isPresent()) role = account.get().isActive() ? account.get().getRole() : "DISABLED";
                }
                return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            }))).build();
    }
}
