package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.dto.request.ParentPickupPreferenceRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GatePolicyBulkOperationFingerprintTest {
    private final GatePolicyManagementService service =
            mock(GatePolicyManagementService.class);

    @Test
    void fingerprintIncludesSortedChildrenAndSemanticReason() {
        UUID parentId = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        ParentPickupPreferenceRequest firstRequest = new ParentPickupPreferenceRequest(
                UUID.randomUUID(),
                true,
                List.of(first, second),
                "Parent enabled pickup preference",
                null,
                null,
                Map.of("schemaVersion", 2,
                        "root", Map.of("type", "WEEKDAY", "values", List.of(1, 2, 3))));
        ParentPickupPreferenceRequest reversedRequest = new ParentPickupPreferenceRequest(
                firstRequest.operationId(),
                true,
                List.of(second, first),
                "Parent enabled pickup preference",
                null,
                null,
                firstRequest.expression());
        ParentPickupPreferenceRequest changedReason = new ParentPickupPreferenceRequest(
                firstRequest.operationId(),
                true,
                List.of(first, second),
                "Different administrative reason",
                null,
                null,
                firstRequest.expression());

        String firstFingerprint = (String) ReflectionTestUtils.invokeMethod(
                service, "fingerprint", parentId, firstRequest);
        String reversedFingerprint = (String) ReflectionTestUtils.invokeMethod(
                service, "fingerprint", parentId, reversedRequest);
        String changedFingerprint = (String) ReflectionTestUtils.invokeMethod(
                service, "fingerprint", parentId, changedReason);

        assertThat(firstFingerprint).isEqualTo(reversedFingerprint);
        assertThat(firstFingerprint).isNotEqualTo(changedFingerprint);
    }
}
