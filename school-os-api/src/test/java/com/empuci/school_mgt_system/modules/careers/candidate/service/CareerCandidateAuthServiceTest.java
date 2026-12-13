package com.empuci.school_mgt_system.modules.careers.candidate.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.request.CareerCandidateRefreshRequest;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.request.CareerCandidateResetPasswordRequest;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidatePasswordResetToken;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateRefreshToken;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.*;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidateJwtService;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CareerCandidateAuthServiceTest {

    @Mock CareerCandidateAccountRepository accountRepository;
    @Mock CareerCandidateProfileRepository profileRepository;
    @Mock CareerCandidateEmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock CareerCandidatePasswordResetTokenRepository passwordResetTokenRepository;
    @Mock CareerCandidateRefreshTokenRepository refreshTokenRepository;
    @Mock CareerCandidateRefreshTokenRevocationService revocationService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock CareerCandidateJwtService jwtService;
    @Mock NotificationService notificationService;
    @Mock PlatformThemeService platformThemeService;
    @Mock RateLimitBucketStore rateLimitBucketStore;

    CareerCandidateAuthService service;

    @BeforeEach
    void setUp() {
        service = new CareerCandidateAuthService(
                accountRepository, profileRepository, emailVerificationTokenRepository,
                passwordResetTokenRepository, refreshTokenRepository, revocationService,
                passwordEncoder, jwtService, notificationService, platformThemeService, rateLimitBucketStore
        );
        lenient().when(rateLimitBucketStore.consume(anyList())).thenReturn(new RateLimitBucketStore.Decision(true, 0));
        lenient().when(jwtService.hashToken(anyString())).thenAnswer(inv -> "HASH:" + inv.getArgument(0));
    }

    @Test
    void refreshReuseRevokesFamilyEvenWhenRequestFails() {
        UUID family = UUID.randomUUID();
        CareerCandidateAccount account = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("a@b.com").passwordHash("h").firstName("A").lastName("B").active(true).build();
        CareerCandidateRefreshToken revoked = CareerCandidateRefreshToken.builder()
                .id(UUID.randomUUID()).candidate(account).tokenHash("HASH:raw").tokenFamily(family)
                .issuedAt(Instant.now().minusSeconds(60)).expiresAt(Instant.now().plusSeconds(3600))
                .revokedAt(Instant.now().minusSeconds(10)).build();

        when(refreshTokenRepository.findByTokenHashForUpdate("HASH:raw")).thenReturn(Optional.of(revoked));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.refresh(new CareerCandidateRefreshRequest("raw"), "ua", "127.0.0.1"));

        assertEquals(401, ex.getStatusCode().value());
        verify(revocationService).revokeFamily(family);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void logoutRevokesTokenFamilyAndIsIdempotent() {
        UUID family = UUID.randomUUID();
        CareerCandidateAccount account = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("a@b.com").passwordHash("h").firstName("A").lastName("B").active(true).build();
        CareerCandidateRefreshToken token = CareerCandidateRefreshToken.builder()
                .id(UUID.randomUUID()).candidate(account).tokenHash("HASH:raw").tokenFamily(family)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build();
        when(refreshTokenRepository.findByTokenHash("HASH:raw")).thenReturn(Optional.of(token));

        service.logout(new CareerCandidateRefreshRequest("raw"));
        service.logout(new CareerCandidateRefreshRequest("raw"));
        service.logout(null);
        service.logout(new CareerCandidateRefreshRequest(" "));

        verify(revocationService, times(2)).revokeFamily(family);
    }

    @Test
    void resetPasswordRevokesAllCandidateRefreshTokens() {
        UUID candidateId = UUID.randomUUID();
        CareerCandidateAccount account = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").passwordHash("old").firstName("A").lastName("B").active(true).build();
        CareerCandidatePasswordResetToken token = CareerCandidatePasswordResetToken.builder()
                .id(UUID.randomUUID()).candidate(account).tokenHash("HASH:reset").expiresAt(Instant.now().plusSeconds(600)).build();
        lenient().when(refreshTokenRepository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty()); // not used
        when(passwordResetTokenRepository.findByTokenHashAndConsumedAtIsNull("HASH:reset")).thenReturn(Optional.of(token));
        when(passwordResetTokenRepository.findByCandidateIdAndConsumedAtIsNull(candidateId)).thenReturn(List.of(token));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded");

        service.resetPassword(new CareerCandidateResetPasswordRequest("reset", "new-password"), "127.0.0.1");

        verify(passwordEncoder).encode("new-password");
        verify(refreshTokenRepository).revokeAllForCandidate(eq(candidateId), any(Instant.class));
        verify(accountRepository).save(argThat(a -> "encoded".equals(a.getPasswordHash())));
    }
}
