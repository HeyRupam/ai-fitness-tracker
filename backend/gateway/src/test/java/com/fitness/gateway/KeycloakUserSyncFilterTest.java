package com.fitness.gateway;

import com.fitness.gateway.user.ResgisterRequest;
import com.fitness.gateway.user.UserResponse;
import com.fitness.gateway.user.UserService;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link KeycloakUserSyncFilter}, the one clear seam in the gateway.
 * Keycloak is not involved: the filter only parses the JWT (Spring Security has
 * already verified its signature by the time this filter runs), so a locally signed
 * token is enough. {@link UserService} is mocked, so the user service is not called.
 */
@ExtendWith(MockitoExtension.class)
class KeycloakUserSyncFilterTest {

    /** 256-bit secret; only used so Nimbus will produce a parseable compact JWT. */
    private static final byte[] TEST_SECRET =
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    @Mock
    private UserService userService;

    @Mock
    private WebFilterChain chain;

    @InjectMocks
    private KeycloakUserSyncFilter filter;

    private static String signedToken(String subject) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .claim("email", "jane@example.com")
                .claim("given_name", "Jane")
                .claim("family_name", "Doe")
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_SECRET));
        return jwt.serialize();
    }

    @Test
    void filter_validTokenForKnownUser_setsUserIdHeaderFromTokenSubject() throws Exception {
        when(userService.validateUser("kc-123")).thenReturn(Mono.just(true));
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/activities")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedToken("kc-123")));

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> forwarded = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(forwarded.capture());
        assertThat(forwarded.getValue().getRequest().getHeaders().getFirst("X-User-ID"))
                .isEqualTo("kc-123");
    }

    @Test
    void filter_clientSuppliedUserIdHeader_isOverwrittenWithTokenSubject() throws Exception {
        when(userService.validateUser("kc-123")).thenReturn(Mono.just(true));
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/activities")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedToken("kc-123"))
                        .header("X-User-ID", "kc-someone-else"));

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> forwarded = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(forwarded.capture());
        assertThat(forwarded.getValue().getRequest().getHeaders().getFirst("X-User-ID"))
                .isEqualTo("kc-123");
    }

    @Test
    void filter_unknownUser_registersUserBeforeForwardingRequest() throws Exception {
        when(userService.validateUser("kc-new")).thenReturn(Mono.just(false));
        when(userService.registerUser(any(ResgisterRequest.class)))
                .thenReturn(Mono.just(new UserResponse()));
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/activities")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedToken("kc-new")));

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ResgisterRequest> registered = ArgumentCaptor.forClass(ResgisterRequest.class);
        verify(userService).registerUser(registered.capture());
        assertThat(registered.getValue().getKeycloakId()).isEqualTo("kc-new");
        assertThat(registered.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(registered.getValue().getFirstName()).isEqualTo("Jane");
        verify(chain).filter(any(ServerWebExchange.class));
    }

    @Test
    void filter_noBearerToken_forwardsWithoutCallingUserService() {
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/activities").header("X-User-ID", "kc-spoofed"));

        filter.filter(exchange, chain).block();

        verifyNoInteractions(userService);
        verify(chain).filter(exchange);
    }
}
