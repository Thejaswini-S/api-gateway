package com.gateway.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

// @Service tells Spring: "this is a business logic class, manage it as a bean"
// It gets injected into AuthFilter and AuthController automatically
@Service
public class JwtService {

    // @Value reads the value from application.yml → jwt.secret
    // Spring injects it here when the app starts
    @Value("${jwt.secret}")
    private String secret;

    // Converts the plain string secret into a cryptographic key
    // HMAC-SHA256 requires the key to be at least 256 bits (32 characters)
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // ── Generate Token ──────────────────────────────────────────────────────
    // Called by AuthController when user hits POST /auth/token
    // expirationMs comes from application.yml → jwt.expiration (3600000 = 1 hour)
    public String generateToken(String userId, long expirationMs) {
        return Jwts.builder()
                .subject(userId)                                             // who this token belongs to
                .issuedAt(new Date())                                        // when it was created
                .expiration(new Date(System.currentTimeMillis() + expirationMs)) // when it expires
                .signWith(getSigningKey())                                   // sign with secret key
                .compact();                                                  // build the final string
    }

    // ── Extract Claims ──────────────────────────────────────────────────────
    // Claims = the payload inside the token (userId, expiry, issued time etc.)
    // This method decodes and VERIFIES the token in one step:
    //   - checks the signature matches (not tampered)
    //   - called internally by the methods below
    // Throws JwtException automatically if signature is wrong or token is malformed
    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())   // use same key to verify signature
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    // ── Extract User ID ─────────────────────────────────────────────────────
    // Reads the "subject" field from the token payload → that's the userId
    // Called by AuthFilter to get "alice" from the token, then sets X-User-Id header
    public String extractUserId(String token) {
        return extractClaims(token).getSubject();
    }

    // ── Validate Token ──────────────────────────────────────────────────────
    // Returns true only if:
    //   1. Token signature is valid (not tampered)
    //   2. Token has not expired
    // Called by AuthFilter before allowing the request through
    public boolean isTokenValid(String token) {
        try {
            Claims claims = extractClaims(token);
            return !claims.getExpiration().before(new Date()); // expiry > now
        } catch (Exception e) {
            // Any exception (bad signature, malformed, expired) → invalid
            return false;
        }
    }
}
