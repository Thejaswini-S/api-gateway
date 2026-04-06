package com.gateway.filter;

import com.gateway.service.RateLimiterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

// Runs AFTER AuthFilter (order -2), so exchange attributes already contain the userId.
// Applies the sliding-window rate limit per user.
// Public paths are skipped — no userId means there's nothing to rate-limit against.
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimiterFilter implements GlobalFilter, Ordered {

    private final RateLimiterService rateLimiterService;

    // Must mirror AuthFilter's whitelist — these requests have no userId attribute.
    private static final List<String> PUBLIC_PATHS = List.of("/auth/", "/actuator/");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // ── Public paths: skip rate limiting ────────────────────────────────
        if (PUBLIC_PATHS.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        // ── Read userId set by AuthFilter ───────────────────────────────────
        // AuthFilter runs first (order -2) and stores userId in exchange attributes.
        // If the attribute is missing something went wrong — reject with 401.
        String userId = (String) exchange.getAttributes().get(AuthFilter.USER_ID_ATTR);
        if (userId == null) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        // ── Check sliding-window rate limit in Redis ─────────────────────────
        // RateLimiterService returns a Mono so this stays fully non-blocking.
        return rateLimiterService.checkRateLimit(userId)
                .flatMap(result -> {
                    if (result.allowed()) {
                        // Request is within the allowed window — forward it
                        log.info("← {} | user={} requests={}/{}", path, userId,
                                result.currentCount(), "limit");
                        return chain.filter(exchange);
                    }

                    // ── Rate limit exceeded: return 429 ─────────────────────
                    // Retry-After header (seconds) tells the client when to retry.
                    long retryAfterSeconds = Math.max(1L, result.retryAfterMillis() / 1000);
                    log.warn("← {} | user={} RATE LIMITED — retry in {}s", path, userId, retryAfterSeconds);

                    exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                    exchange.getResponse().getHeaders()
                            .set("Retry-After", String.valueOf(retryAfterSeconds));
                    return exchange.getResponse().setComplete();
                });
    }

    @Override
    public int getOrder() {
        // Runs after AuthFilter (order -2). Must be higher (less negative) number.
        return -1;
    }
}
