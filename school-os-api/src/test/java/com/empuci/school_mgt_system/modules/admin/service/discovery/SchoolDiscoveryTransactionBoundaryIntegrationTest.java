package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoverySessionRepository;
import com.empuci.school_mgt_system.modules.identity.dto.discovery.DiscoveryDtos.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Proves the boundary: the discovery session is consumed and COMMITTED in
 * school_admin_db before any school account lookup starts in school_db.
 */
@SpringBootTest(properties = {
        "app.school-discovery.hmac-key=boundary-test-hmac-key-0123456789abcdef",
        "app.school-discovery.token-secret=boundary-test-token-secret-0123456789abcdef"
})
@ActiveProfiles("dev")
class SchoolDiscoveryTransactionBoundaryIntegrationTest {

    @Autowired private SchoolDiscoveryService service;
    @Autowired private SchoolDiscoverySessionRepository sessions;
    @Autowired private SchoolDiscoveryTokenService tokens;

    @MockitoBean private SchoolDiscoveryMailService mailService;
    @MockitoBean private SchoolDiscoveryEligibilityService eligibilityService;

    @Test
    void tokenConsumptionCommitsBeforeSchoolLookupEvenWhenSchoolDbFails() {
        String email = "boundary@example.com";
        String ip = "203.0.113.99";

        service.start(email, ip);
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendCode(eq(email), code.capture(), eq(10));
        VerifyResponse issued = service.verify(email, code.getValue(), ip);
        UUID sessionId = tokens.parseDiscoveryToken(issued.discoveryToken()).sessionId();

        assertThat(sessions.findById(sessionId)).isPresent();
        assertThat(sessions.findById(sessionId).orElseThrow().getConsumedAt()).isNull();

        when(eligibilityService.findEligible(email)).thenThrow(new IllegalStateException("school_db unavailable"));

        assertThatThrownBy(() -> service.schools(issued.discoveryToken(), email, ip))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("school_db unavailable");

        assertThat(sessions.findById(sessionId).orElseThrow().getConsumedAt()).isNotNull();
        verify(eligibilityService).findEligible(email);
    }
}
