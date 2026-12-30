package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipReconciliation;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleStatus;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyClassRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipReconciliationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyEvaluationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleStudentRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleTargetRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalSuspensionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GatePolicyRemediationFreezeTest {
    @Mock private GatePolicyRuleRepository ruleRepository;
    @Mock private GatePolicyRuleTargetRepository targetRepository;
    @Mock private GatePolicyRuleStudentRepository ruleStudentRepository;
    @Mock private GateParentRelationshipReconciliationRepository reconciliationRepository;
    @Mock private GatePolicyEvaluationRepository evaluationRepository;
    @Mock private ParentStudentMappingRepository parentMappingRepository;
    @Mock private UserRepository userRepository;
    @Mock private GateConfigurationRepository gateConfigurationRepository;
    @Mock private GateDismissalPolicyClassRepository policyClassRepository;
    @Mock private GateDismissalPolicyWindowRepository policyWindowRepository;
    @Mock private StudentDismissalAuthorizationRepository legacyAuthorizationRepository;
    @Mock private StudentDismissalDecisionRepository legacyDecisionRepository;
    @Mock private StudentDismissalDecisionWindowRepository legacyDecisionWindowRepository;
    @Mock private StudentDismissalSuspensionRepository legacySuspensionRepository;

    private GatePolicyEvaluator evaluator;
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(organizationId);
        evaluator = new GatePolicyEvaluator(
                ruleRepository,
                targetRepository,
                ruleStudentRepository,
                reconciliationRepository,
                parentMappingRepository,
                evaluationRepository,
                userRepository,
                new GatePolicyExpressionValidator(),
                gateConfigurationRepository,
                policyClassRepository,
                policyWindowRepository,
                legacyAuthorizationRepository,
                legacyDecisionRepository,
                legacyDecisionWindowRepository,
                legacySuspensionRepository,
                new StudentDismissalPolicyEvaluator());
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void defaultOffUsesLegacyPolicyAndDoesNotReadV126Rules() {
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId)
                .timezone("Africa/Lagos")
                .organization(organization)
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now().minusYears(12))
                .isArchived(false)
                .build();
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .active(true)
                .pickupVerificationRequired(true)
                .selfDismissalEnabled(false)
                .build();

        when(gateConfigurationRepository.findByBranchIdAndOrganizationId(
                branchId, organizationId)).thenReturn(Optional.of(configuration));
        when(policyClassRepository.findAllByGateConfigurationId(configuration.getId()))
                .thenReturn(List.of());
        when(policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(
                configuration.getId())).thenReturn(List.of());
        when(legacyAuthorizationRepository.findByOrganizationIdAndBranchIdAndStudentProfileId(
                organizationId, branchId, student.getId())).thenReturn(Optional.empty());

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluate(student, Instant.now(), null);

        assertThat(result.outcome()).isIn(
                GatePolicyEvaluationOutcome.REQUIRE_PICKUP,
                GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT);
        verifyNoInteractions(ruleRepository, targetRepository, ruleStudentRepository,
                reconciliationRepository, evaluationRepository);
    }

    @Test
    void defaultOffRejectsUnsafePolicyDataWithoutUsingV126() {
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId)
                .timezone("Africa/Lagos")
                .organization(organization)
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now().minusYears(12))
                .isArchived(false)
                .build();

        when(gateConfigurationRepository.findByBranchIdAndOrganizationId(
                branchId, organizationId)).thenReturn(Optional.empty());

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluate(student, Instant.now(), null);

        assertThat(result.failClosed()).isTrue();
        assertThat(result.outcome()).isEqualTo(GatePolicyEvaluationOutcome.FAIL_CLOSED);
        verifyNoInteractions(ruleRepository, targetRepository, ruleStudentRepository,
                reconciliationRepository, evaluationRepository);
    }

    @Test
    void zeroMappingDoesNotBlockIndependentDepartureWhenRemediationEnabled() {
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId).timezone("Africa/Lagos").organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now().minusYears(12))
                .isArchived(false)
                .build();

        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId())))
                .thenReturn(List.of());
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, student.getId())).thenReturn(Optional.empty());
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of());

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluate(student, Instant.now(), null);

        assertThat(result.allowIndependent()).isTrue();
        assertThat(result.outcome()).isEqualTo(
                GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT);
    }

    @Test
    void nonMatchingActivePickupRuleDoesNotFailClosedDuringDisplayEvaluation() {
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId).timezone("Africa/Lagos").organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now(ZoneId.of("Africa/Lagos")).minusYears(12))
                .isArchived(false)
                .build();
        int today = LocalDate.now(ZoneId.of("Africa/Lagos")).getDayOfWeek().getValue();
        int otherDay = today == 7 ? 1 : today + 1;
        GatePolicyRule activeRule = GatePolicyRule.builder()
                .id(UUID.randomUUID())
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                .status(GatePolicyRuleStatus.ACTIVE)
                .expression(Map.of(
                        "schemaVersion", 1,
                        "root", Map.of("type", "WEEKDAY", "values", List.of(otherDay))))
                .build();
        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId())))
                .thenReturn(List.of());
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, student.getId())).thenReturn(Optional.empty());
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(activeRule));

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluateForDisplay(student, Instant.now());

        assertThat(result.outcome()).isEqualTo(GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT);
        assertThat(result.failClosed()).isFalse();
        assertThat(result.pickupRequired()).isFalse();
        verifyNoInteractions(evaluationRepository);
    }

    @Test
    void invalidActivePickupRuleStillFailsClosedDuringDisplayEvaluation() {
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId).timezone("Africa/Lagos").organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now(ZoneId.of("Africa/Lagos")).minusYears(12))
                .isArchived(false)
                .build();
        GatePolicyRule invalidRule = GatePolicyRule.builder()
                .id(UUID.randomUUID())
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                .status(GatePolicyRuleStatus.ACTIVE)
                .expression(Map.of("schemaVersion", 1, "root", Map.of("type", "UNSUPPORTED")))
                .build();
        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId())))
                .thenReturn(List.of());
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, student.getId())).thenReturn(Optional.empty());
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(invalidRule));

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluateForDisplay(student, Instant.now());

        assertThat(result.outcome()).isEqualTo(GatePolicyEvaluationOutcome.FAIL_CLOSED);
        assertThat(result.failClosed()).isTrue();
        verifyNoInteractions(evaluationRepository);
    }

    @Test
    void policyRepositoryFailureReturnsFailClosedEvenWhenAuditPersistenceIsUnavailable() {
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId).timezone("Africa/Lagos").organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now().minusYears(12))
                .isArchived(false)
                .build();

        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenThrow(new IllegalStateException("policy repository unavailable"));
        doThrow(new IllegalStateException("audit unavailable"))
                .when(evaluationRepository).saveAndFlush(any());

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluate(student, Instant.now(), null);

        assertThat(result.failClosed()).isTrue();
        assertThat(result.outcome()).isEqualTo(
                GatePolicyEvaluationOutcome.FAIL_CLOSED);
        assertThat(result.explanation()).contains("audit persistence");
    }

    @Test
    void multipleMappingUsesOnlyResolvedParentPreferenceWhenRemediated() {
        ReflectionTestUtils.setField(evaluator, "remediationEnabled", true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = Branch.builder()
                .id(branchId).timezone("Africa/Lagos").organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .dateOfBirth(LocalDate.now().minusYears(12))
                .isArchived(false)
                .build();
        User parent1 = new User();
        parent1.setId(UUID.randomUUID());
        parent1.setOrganization(organization);
        User parent2 = new User();
        parent2.setId(UUID.randomUUID());
        parent2.setOrganization(organization);
        ParentStudentMapping mapping1 = ParentStudentMapping.builder()
                .organizationId(organizationId)
                .parent(parent1)
                .studentProfile(student)
                .build();
        ParentStudentMapping mapping2 = ParentStudentMapping.builder()
                .organizationId(organizationId)
                .parent(parent2)
                .studentProfile(student)
                .build();
        GateParentRelationshipReconciliation reconciliation =
                GateParentRelationshipReconciliation.builder()
                        .organization(organization)
                        .studentProfile(student)
                        .status(GateParentRelationshipStatus.RESOLVED)
                        .resolvedParentUser(parent1)
                        .build();

        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId())))
                .thenReturn(List.of(mapping1, mapping2));
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, student.getId())).thenReturn(Optional.of(reconciliation));
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of());

        GatePolicyEvaluator.Evaluation result =
                evaluator.evaluate(student, Instant.now(), null);

        assertThat(result.allowIndependent()).isTrue();
        assertThat(result.outcome()).isEqualTo(
                GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT);
    }
}
