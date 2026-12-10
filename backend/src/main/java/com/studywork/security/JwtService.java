package com.studywork.security;

import com.studywork.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT issuing and validation (jjwt 0.12.x, HMAC-SHA256).
 *
 * <p>Configuration comes from the environment (see .env.example):</p>
 * <ul>
 *   <li>{@code JWT_SECRET} → {@code app.jwt.secret} — must be at least 32 bytes
 *       for HS256 (assumption documented; shorter secrets are rejected by jjwt
 *       with a clear error).</li>
 *   <li>{@code JWT_EXPIRATION} → {@code app.jwt.expiration} — token lifetime in
 *       milliseconds (default 24h).</li>
 * </ul>
 *
 * <p>Claims: {@code sub} = email, {@code userId} (UUID string), {@code role},
 * {@code iat}, {@code exp}.</p>
 */
@Service
public class JwtService {

    public static final String CLAIM_USER_ID = "userId";
    public static final String CLAIM_ROLE = "role";

    private final SecretKey key;
    private final long expirationMillis;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration:86400000}") long expirationMillis) {
        // HS256 requires a >= 32 byte key.
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = expirationMillis;
    }

    /** Generates a signed JWT for the given user (userId/email/role claims). */
    public String generateToken(User user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(user.getEmail())
                .claim(CLAIM_USER_ID, user.getId() != null ? user.getId().toString() : null)
                .claim(CLAIM_ROLE, user.getRole() != null ? user.getRole().name() : null)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMillis))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Validates signature + expiry; never throws for invalid tokens. */
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public UUID extractUserId(String token) {
        String raw = parseClaims(token).get(CLAIM_USER_ID, String.class);
        return raw == null ? null : UUID.fromString(raw);
    }

    public String extractRole(String token) {
        return parseClaims(token).get(CLAIM_ROLE, String.class);
    }

    public long getExpirationMillis() {
        return expirationMillis;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
