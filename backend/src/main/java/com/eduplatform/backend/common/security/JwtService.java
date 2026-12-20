package com.eduplatform.backend.common.security;

import com.eduplatform.backend.auth.User;
import com.eduplatform.backend.auth.UserRole;
import com.eduplatform.backend.common.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey secretKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    public JwtService(AppProperties properties) {
        byte[] raw = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (raw.length < 32) {
            raw = sha256Bytes(properties.jwt().secret());
        }
        this.secretKey = Keys.hmacShaKeyFor(raw);
        this.accessExpirationMs = properties.jwt().accessExpirationMs();
        this.refreshExpirationMs = properties.jwt().refreshExpirationMs();
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(accessExpirationMs)))
                .signWith(secretKey)
                .compact();
    }

    public String generateRawRefreshToken() {
        return UUID.randomUUID() + "." + UUID.randomUUID();
    }

    public Instant calculateRefreshExpiry() {
        return Instant.now().plusMillis(refreshExpirationMs);
    }

    public CurrentUser parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Long uid = claims.get("uid", Number.class).longValue();
        String role = claims.get("role", String.class);
        return new CurrentUser(uid, claims.getSubject(), UserRole.valueOf(role));
    }

    public String hashToken(String rawToken) {
        return HexFormat.of().formatHex(sha256Bytes(rawToken));
    }

    private byte[] sha256Bytes(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
