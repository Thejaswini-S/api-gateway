package com.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

// @EnableWebFluxSecurity: enables Spring Security for reactive (WebFlux) apps
// We need this annotation to be able to configure and override the defaults
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                // CSRF disabled: not needed for stateless JWT APIs
                // CSRF is only relevant for browser-based session cookies
                .csrf(ServerHttpSecurity.CsrfSpec::disable)

                // Permit ALL requests here — don't block anything at the Security layer
                // Our AuthFilter handles authentication manually using JWT
                // If we didn't do this, Spring Security would block everything by default
                .authorizeExchange(exchanges -> exchanges.anyExchange().permitAll())

                .build();
    }
}
