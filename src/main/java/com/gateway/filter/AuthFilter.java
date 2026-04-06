package com.gateway.filter;

import com.gateway.service.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

// GlobalFilter: runs for EVERY request that passes through the gateway.
// Ordered: lets us control execution order relative to other filters.
// Order -2 means this runs before RateLimiterFilter (order -1).
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthFilter implements GlobalFilter, Ordered {

    private final JwtService jwtService;

    // These paths bypass JWT validation entirely.
    //   /auth/     → the token-issuing endpoint (you can't require a token to get a token)
    //   /actuator/ → health check used by load balancers and monitoring tools
    private static final List<String> PUBLIC_PATHS = List.of("/auth/", "/actuator/");

    // Exchange attribute key — AuthFilter writes userId here so RateLimiterFilter can read it
    // without having to parse the JWT a second time.
    public static final String USER_ID_ATTR = "X-User-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // ── Public paths: skip auth ─────────────────────────────────────────
        if (PUBLIC_PATHS.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        // ── Require Authorization: Bearer <token> ───────────────────────────
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("→ {} | missing or malformed Authorization header", path);
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        String token = authHeader.substring(7); // strip the "Bearer " prefix

        // ── Validate JWT (signature + expiry) ───────────────────────────────
        if (!jwtService.isTokenValid(token)) {
            log.warn("→ {} | invalid or expired token", path);
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        // ── Token is valid: extract userId ──────────────────────────────────
        String userId = jwtService.extractUserId(token);
        log.info("→ {} | user={}", path, userId);

        // Store userId in exchange attributes so RateLimiterFilter can read it
        // without needing to parse the JWT again.
        exchange.getAttributes().put(USER_ID_ATTR, userId);

        // Mutate the request: add X-User-Id header so downstream microservices
        // know who made the request without needing to validate the JWT themselves.
        ServerWebExchange mutated = exchange.mutate()
                .request(r -> r.header(USER_ID_ATTR, userId))
                .build();

        return chain.filter(mutated);
    }

    @Override
    public int getOrder() {
        // Runs before RateLimiterFilter (-1) so userId is available via exchange attributes.
        return -2;
    }
}
