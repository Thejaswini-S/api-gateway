package com.gateway.controller;

import com.gateway.service.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

// @RestController + @RequestMapping: exposes HTTP endpoints under /auth
// This is a WebFlux reactive controller — methods return Mono<> instead of plain objects
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final JwtService jwtService;

    // Reads jwt.expiration from application.yml (3600000ms = 1 hour by default)
    @Value("${jwt.expiration}")
    private long expirationMs;

    // ── POST /auth/token ────────────────────────────────────────────────────
    // Request body:  { "userId": "alice" }
    // Response body: { "token": "eyJhbGci..." }
    //
    // In a production system this endpoint would verify credentials (username/password)
    // against a user store before issuing a token. Here it trusts the userId directly
    // so you can test the gateway without a separate auth service.
    @PostMapping("/token")
    public Mono<ResponseEntity<TokenResponse>> getToken(@RequestBody TokenRequest request) {
        String token = jwtService.generateToken(request.userId(), expirationMs);
        return Mono.just(ResponseEntity.ok(new TokenResponse(token)));
    }

    // ── Inner records ────────────────────────────────────────────────────────
    // Java records: immutable DTOs with auto-generated constructor, getters, equals, hashCode.
    // Jackson deserialises/serialises these automatically.

    // Request body: the userId to embed in the token (e.g. "alice")
    public record TokenRequest(String userId) {}

    // Response body: the signed JWT string the client must send as Bearer token
    public record TokenResponse(String token) {}
}
