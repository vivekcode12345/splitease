package com.splitease.security;

import com.splitease.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository);
        ReflectionTestUtils.setField(service, "refreshExpirationMs", 604_800_000L);
        lenient().when(repository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            if (token.getId() == null) {
                token.setId(99L);
            }
            return token;
        });
    }

    private User user() {
        return User.builder().id(7L).name("Test User").email("test@example.com").passwordHash("hash").build();
    }

    private RefreshToken presentedToken(Instant revokedAt, Long replacedById, Instant expiresAt) {
        return RefreshToken.builder()
                .id(11L)
                .user(user())
                .familyId("family-1")
                .tokenHash(RefreshTokenService.hashToken("presented"))
                .createdAt(Instant.now().minusSeconds(60))
                .expiresAt(expiresAt)
                .revokedAt(revokedAt)
                .replacedById(replacedById)
                .build();
    }

    @Test
    void issueStoresOnlyTheHashAndSetsSevenDayExpiry() {
        RefreshTokenService.IssuedRefreshToken issued = service.issue(user(), "agent", "192.0.2.1");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        RefreshToken saved = captor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hashToken(issued.rawToken()));
        assertThat(saved.getTokenHash()).isNotEqualTo(issued.rawToken());
        assertThat(saved.getFamilyId()).hasSize(36);
        assertThat(saved.getExpiresAt()).isAfter(Instant.now().plusSeconds(604_000));
        assertThat(issued.rawToken()).hasSize(43);
    }

    @Test
    void hashTokenMatchesKnownSha256Vector() {
        assertThat(RefreshTokenService.hashToken(""))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(RefreshTokenService.generateRawToken())
                .isNotEqualTo(RefreshTokenService.generateRawToken());
    }

    @Test
    void rotateLinksSuccessorAndRevokesPresentedToken() {
        RefreshToken presented = presentedToken(null, null, Instant.now().plusSeconds(3600));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hashToken("presented")))
                .thenReturn(Optional.of(presented));

        RefreshTokenService.RotationResult result = service.rotate("presented", "agent", "192.0.2.1");

        assertThat(result.status()).isEqualTo(RefreshTokenService.RotationStatus.SUCCESS);
        assertThat(result.issued().token().getFamilyId()).isEqualTo("family-1");
        assertThat(presented.getRevokedAt()).isNotNull();
        assertThat(presented.getReplacedById()).isEqualTo(result.issued().token().getId());
        verify(repository, never()).revokeFamily(any(), any());
    }

    @Test
    void rotateWithinGraceWindowReturnsGraceWithoutRevokingFamily() {
        RefreshToken presented = presentedToken(
                Instant.now().minusSeconds(5), 42L, Instant.now().plusSeconds(3600));
        when(repository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(presented));

        RefreshTokenService.RotationResult result = service.rotate("presented", "agent", "192.0.2.1");

        assertThat(result.status()).isEqualTo(RefreshTokenService.RotationStatus.GRACE);
        assertThat(result.issued()).isNull();
        verify(repository, never()).revokeFamily(any(), any());
    }

    @Test
    void rotateReusedTokenAfterGraceRevokesWholeFamily() {
        RefreshToken presented = presentedToken(
                Instant.now().minusSeconds(60), 42L, Instant.now().plusSeconds(3600));
        when(repository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(presented));

        RefreshTokenService.RotationResult result = service.rotate("presented", "agent", "192.0.2.1");

        assertThat(result.status()).isEqualTo(RefreshTokenService.RotationStatus.REUSE);
        verify(repository).revokeFamily(eq("family-1"), any());
    }

    @Test
    void rotateLoggedOutTokenIsTreatedAsReuse() {
        RefreshToken presented = presentedToken(
                Instant.now().minusSeconds(3600), null, Instant.now().plusSeconds(3600));
        when(repository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(presented));

        RefreshTokenService.RotationResult result = service.rotate("presented", "agent", "192.0.2.1");

        assertThat(result.status()).isEqualTo(RefreshTokenService.RotationStatus.REUSE);
        verify(repository).revokeFamily(eq("family-1"), any());
    }

    @Test
    void rotateExpiredAndUnknownTokensAreRejected() {
        RefreshToken expired = presentedToken(null, null, Instant.now().minusSeconds(1));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hashToken("presented")))
                .thenReturn(Optional.of(expired));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hashToken("missing")))
                .thenReturn(Optional.empty());

        assertThat(service.rotate("presented", "agent", "192.0.2.1").status())
                .isEqualTo(RefreshTokenService.RotationStatus.EXPIRED);
        assertThat(service.rotate("missing", "agent", "192.0.2.1").status())
                .isEqualTo(RefreshTokenService.RotationStatus.INVALID);
        verify(repository, never()).revokeFamily(any(), any());
    }

    @Test
    void revokeFamilyForTokenRevokesOnlyWhenTokenIsKnown() {
        RefreshToken presented = presentedToken(null, null, Instant.now().plusSeconds(3600));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hashToken("presented")))
                .thenReturn(Optional.of(presented));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hashToken("missing")))
                .thenReturn(Optional.empty());

        service.revokeFamilyForToken("presented");
        service.revokeFamilyForToken("missing");
        service.revokeFamilyForToken(null);

        verify(repository).revokeFamily(eq("family-1"), any());
    }

    @Test
    void revokeAllForUserDelegatesToRepository() {
        service.revokeAllForUser(7L);
        verify(repository).revokeAllForUser(eq(7L), any());
    }
}

class RefreshTokenCleanupJobTest {

    @Test
    void deletesTokensExpiredMoreThanOneDayAgo() {
        RefreshTokenRepository repository = org.mockito.Mockito.mock(RefreshTokenRepository.class);
        RefreshTokenCleanupJob job = new RefreshTokenCleanupJob(repository);
        Instant before = Instant.now().minus(1, java.time.temporal.ChronoUnit.DAYS);

        job.deleteExpiredTokens();

        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        org.mockito.Mockito.verify(repository).deleteByExpiresAtBefore(captor.capture());
        assertThat(captor.getValue()).isBetween(before.minusSeconds(5), before.plusSeconds(5));
    }
}
