package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateIdentityPreviewRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateIdentityRejectRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentCandidateIdentityPreviewAccessPolicyTest {

    @Test
    void previewPhotoAndRejectionRequireSessionInvigilationAccess() throws NoSuchMethodException {
        assertSessionAccess("previewCandidateIdentity",
                UUID.class, UUID.class, AssessmentCandidateIdentityPreviewRequest.class);
        assertSessionAccess("candidateIdentityPhoto", UUID.class, UUID.class, UUID.class);
        assertSessionAccess("rejectCandidateIdentity",
                UUID.class, UUID.class, AssessmentCandidateIdentityRejectRequest.class);
    }

    private static void assertSessionAccess(String method, Class<?>... parameters) throws NoSuchMethodException {
        String expression = AssessmentController.class.getMethod(method, parameters)
                .getAnnotation(PreAuthorize.class).value();
        assertThat(expression)
                .contains("assessmentInvigilatorAssignmentAccessService.isAssigned")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'")
                .doesNotContain("GATE_ARRIVAL_RECORD", "GATE_DEPARTURE_RECORD", "STUDENT_VIEW");
    }
}
