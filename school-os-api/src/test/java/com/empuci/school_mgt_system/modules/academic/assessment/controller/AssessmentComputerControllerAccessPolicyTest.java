package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerCreateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerStatusRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCodePolicyRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceLeaseRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceRecoveryRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceLeaseReleaseRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentComputerControllerAccessPolicyTest {

    @Test
    void candidateCodePolicyRequiresOrganizationScopedManagementPermissions() throws NoSuchMethodException {
        assertThat(preAuthorize("candidateCodePolicy"))
                .contains("hasOrganizationPermission", "'ASSESSMENT_MANAGE_VENUES'");
        assertThat(preAuthorize("updateCandidateCodePolicy", AssessmentCandidateCodePolicyRequest.class))
                .contains("hasOrganizationPermission", "'ASSESSMENT_MANAGE_VENUES'",
                        "'ASSESSMENT_MANAGE_INVIGILATORS'");
    }

    @Test
    void computerAdministrationRemainsRestrictedToVenueManagers() throws NoSuchMethodException {
        assertThat(preAuthorize("register", AssessmentComputerCreateRequest.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'");
        assertThat(preAuthorize("list", java.util.UUID.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'");
        assertThat(preAuthorize("updateStatus", java.util.UUID.class, AssessmentComputerStatusRequest.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'");
        assertThat(preAuthorize("rotateEnrollmentCode", java.util.UUID.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'");
    }

    @Test
    void assignedInvigilatorsCanOperateSessionsButRecoveryStillRequiresBothManagementPermissions()
            throws NoSuchMethodException {
        assertThat(preAuthorize("sessionStatus", java.util.UUID.class, java.util.UUID.class))
                .contains("assessmentInvigilatorAssignmentAccessService.isAssigned")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'");
        assertThat(preAuthorize("assignCandidate", java.util.UUID.class, java.util.UUID.class,
                java.util.UUID.class, AssessmentDeviceLeaseRequest.class))
                .contains("assessmentInvigilatorAssignmentAccessService.isAssigned")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'");
        assertThat(preAuthorize("issueCredential", java.util.UUID.class, java.util.UUID.class,
                java.util.UUID.class))
                .contains("assessmentInvigilatorAssignmentAccessService.isAssigned")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'");
        assertThat(preAuthorize("recoverAssignment", java.util.UUID.class, java.util.UUID.class,
                java.util.UUID.class, AssessmentDeviceRecoveryRequest.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'")
                .doesNotContain("assessmentInvigilatorAssignmentAccessService.isAssigned");
    }

    @Test
    void administrativeAssignmentReleaseRequiresVenueAndInvigilatorManagementPermissions()
            throws NoSuchMethodException {
        assertThat(preAuthorize("releaseAssignment", java.util.UUID.class, java.util.UUID.class,
                java.util.UUID.class, AssessmentDeviceLeaseReleaseRequest.class))
                .contains("'ASSESSMENT_MANAGE_VENUES'")
                .contains("'ASSESSMENT_MANAGE_INVIGILATORS'");
    }

    private static String preAuthorize(String method, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        return AssessmentComputerController.class.getMethod(method, parameterTypes)
                .getAnnotation(PreAuthorize.class).value();
    }
}
