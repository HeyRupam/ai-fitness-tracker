package com.fitness.gateway;

import com.fitness.gateway.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Security slice test for {@link SecurityConfig}. The real filter chain runs, but the
 * {@link ReactiveJwtDecoder} is mocked, so no Keycloak or JWKS endpoint is contacted.
 * No route is registered in this slice, so an authenticated request that passes security
 * ends in a 404, which is enough to show it was not rejected with a 401.
 */
@WebFluxTest
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String VALID_TOKEN = "valid-token";

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ReactiveJwtDecoder jwtDecoder;

    // Required by KeycloakUserSyncFilter, which the slice picks up as a WebFilter.
    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp() {
        Jwt jwt = Jwt.withTokenValue(VALID_TOKEN)
                .header("alg", "none")
                .subject("kc-123")
                .claims(claims -> claims.putAll(Map.of("email", "jane@example.com")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        when(jwtDecoder.decode(anyString()))
                .thenReturn(Mono.error(new BadJwtException("invalid token")));
        when(jwtDecoder.decode(VALID_TOKEN)).thenReturn(Mono.just(jwt));
    }

    @Test
    void request_withoutToken_returnsUnauthorized() {
        webTestClient.get().uri("/api/activities")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void request_withInvalidToken_returnsUnauthorized() {
        webTestClient.get().uri("/api/activities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void request_withValidToken_isNotRejectedBySecurity() {
        webTestClient.get().uri("/api/activities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void preflightRequest_withoutToken_isPermittedForAllowedOrigin() {
        // Absolute URI on purpose: Spring's CORS processor needs a request host to decide the
        // Origin is cross-origin, and rejects a preflight that has none with a 403.
        webTestClient.options().uri("http://localhost/api/activities")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
    }
}
