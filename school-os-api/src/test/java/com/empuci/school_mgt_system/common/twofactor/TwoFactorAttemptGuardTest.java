package com.empuci.school_mgt_system.common.twofactor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TwoFactorAttemptGuardTest {

    private TwoFactorProperties properties;
    private TwoFactorAttemptGuard guard;

    @BeforeEach
    void setUp() {
        properties = new TwoFactorProperties();
        properties.setMaxAttempts(3);
        properties.setAttemptWindowSeconds(60);
        guard = new TwoFactorAttemptGuard(properties);
    }

    @Test
    void blocksAfterConfiguredNumberOfFailures() {
        guard.checkAllowed("account:1");
        guard.recordFailure("account:1");
        guard.recordFailure("account:1");
        guard.checkAllowed("account:1");

        guard.recordFailure("account:1");

        assertThatThrownBy(() -> guard.checkAllowed("account:1"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(429);
    }

    @Test
    void successfulAttemptClearsCounter() {
        guard.recordFailure("account:2");
        guard.recordFailure("account:2");
        guard.recordFailure("account:2");

        guard.clear("account:2");

        assertThatCode(() -> guard.checkAllowed("account:2")).doesNotThrowAnyException();
    }

    @Test
    void keysAreIndependent() {
        guard.recordFailure("account:3");
        guard.recordFailure("account:3");
        guard.recordFailure("account:3");

        assertThatThrownBy(() -> guard.checkAllowed("account:3"))
                .isInstanceOf(ResponseStatusException.class);
        assertThatCode(() -> guard.checkAllowed("account:4")).doesNotThrowAnyException();
    }

    @Test
    void tokensAreUrlSafeAndHashedForStorage() {
        String first = TwoFactorTokens.newChallengeToken();
        String second = TwoFactorTokens.newChallengeToken();

        assertThat(first).isNotEqualTo(second);
        assertThat(first).matches("[A-Za-z0-9_-]+");
        assertThat(TwoFactorTokens.hash(first)).isEqualTo(TwoFactorTokens.hash(first));
        assertThat(TwoFactorTokens.hash(first)).isNotEqualTo(first);
    }
}
