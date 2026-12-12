package com.splitease.security;

import com.splitease.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RefreshTokenService {

    static final Duration ROTATION_GRACE = Duration.ofSeconds(10);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${app.jwt.refresh-expiration}")
    private long refreshExpirationMs;

    public record IssuedRefreshToken(String rawToken, RefreshToken token) {
    }

    public enum RotationStatus {
        SUCCESS, INVALID, EXPIRED, GRACE, REUSE
    }

    public record RotationResult(RotationStatus status, IssuedRefreshToken issued) {
    }

    @Transactional
    public IssuedRefreshToken issue(User user, String userAgent, String ip) {
        return issueInFamily(user, UUID.randomUUID().toString(), userAgent, ip, Instant.now());
    }

    @Transactional
    public RotationResult rotate(String rawToken, String userAgent, String ip) {
        Instant now = Instant.now();
        RefreshToken presented = refreshTokenRepository.findByTokenHashForUpdate(hashToken(rawToken))
                .orElse(null);
        if (presented == null) {
            return new RotationResult(RotationStatus.INVALID, null);
        }

        if (presented.isRevoked()) {
            if (presented.getReplacedById() != null
                    && !presented.getRevokedAt().isBefore(now.minus(ROTATION_GRACE))) {
                return new RotationResult(RotationStatus.GRACE, null);
            }
            refreshTokenRepository.revokeFamily(presented.getFamilyId(), now);
            return new RotationResult(RotationStatus.REUSE, null);
        }

        if (presented.isExpired(now)) {
            return new RotationResult(RotationStatus.EXPIRED, null);
        }

        IssuedRefreshToken successor = issueInFamily(
                presented.getUser(), presented.getFamilyId(), userAgent, ip, now);
        presented.setRevokedAt(now);
        presented.setReplacedById(successor.token().getId());
        refreshTokenRepository.save(presented);
        return new RotationResult(RotationStatus.SUCCESS, successor);
    }

    @Transactional
    public void revokeFamilyForToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHashForUpdate(hashToken(rawToken))
                .ifPresent(presented -> refreshTokenRepository.revokeFamily(
                        presented.getFamilyId(), Instant.now()));
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    private IssuedRefreshToken issueInFamily(
            User user, String familyId, String userAgent, String ip, Instant now) {
        String rawToken = generateRawToken();
        RefreshToken token = RefreshToken.builder()
                .user(user)
                .familyId(familyId)
                .tokenHash(hashToken(rawToken))
                .expiresAt(now.plusMillis(refreshExpirationMs))
                .userAgent(truncate(userAgent, 255))
                .ip(truncate(ip, 45))
                .build();
        RefreshToken saved = refreshTokenRepository.save(token);
        return new IssuedRefreshToken(rawToken, saved);
    }

    static String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
