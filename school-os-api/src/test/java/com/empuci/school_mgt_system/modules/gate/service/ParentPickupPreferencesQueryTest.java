package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.dto.request.ParentPickupPreferenceRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentRelationshipReconciliationRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupPreferencesResponse;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipReconciliation;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleHistory;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleStudent;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyBulkOperation;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleScope;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleTarget;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipReconciliationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyBulkOperationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleStudentRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleTargetRepository;
import com.empuci.school_mgt_system.modules.gate.service.GatePolicyBulkOperationReceiptService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.BranchContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ParentPickupPreferencesQueryTest {
    private final GatePolicyRuleRepository ruleRepository = mock(GatePolicyRuleRepository.class);
    private final GatePolicyRuleTargetRepository targetRepository = mock(GatePolicyRuleTargetRepository.class);
    private final GatePolicyRuleStudentRepository ruleStudentRepository = mock(GatePolicyRuleStudentRepository.class);
    private final GatePolicyRuleHistoryRepository ruleHistoryRepository = mock(GatePolicyRuleHistoryRepository.class);
    private final GateParentRelationshipReconciliationRepository reconciliationRepository =
            mock(GateParentRelationshipReconciliationRepository.class);
    private final GateParentRelationshipHistoryRepository reconciliationHistoryRepository =
            mock(GateParentRelationshipHistoryRepository.class);
    private final GatePolicyBulkOperationRepository bulkOperationRepository =
            mock(GatePolicyBulkOperationRepository.class);
    private final StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
    private final ParentStudentMappingRepository parentMappingRepository = mock(ParentStudentMappingRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserRoleAssignmentRepository userRoleAssignmentRepository =
            mock(UserRoleAssignmentRepository.class);
    private final ClassesRepository classesRepository = mock(ClassesRepository.class);
    private final ClassSectionRepository classSectionRepository = mock(ClassSectionRepository.class);
    private final GatePolicyExpressionValidator expressionValidator = new GatePolicyExpressionValidator();
    private final GatePolicyBulkOperationReceiptService bulkOperationReceiptService =
            mock(GatePolicyBulkOperationReceiptService.class);
    private final GatePolicyEvaluator gatePolicyEvaluator = mock(GatePolicyEvaluator.class);

    private final UUID organizationId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private GatePolicyManagementService service;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        service = new GatePolicyManagementService(
                ruleRepository,
                targetRepository,
                ruleStudentRepository,
                ruleHistoryRepository,
                reconciliationRepository,
                reconciliationHistoryRepository,
                bulkOperationRepository,
                studentProfileRepository,
                parentMappingRepository,
                branchRepository,
                userRepository,
                userRoleAssignmentRepository,
                classesRepository,
                classSectionRepository,
                expressionValidator,
                bulkOperationReceiptService,
                gatePolicyEvaluator);
        User parent = user(parentId);
        when(userRepository.findByOrganizationIdAndId(organizationId, parentId))
                .thenReturn(Optional.of(parent));
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true, false, false, false, List.of(),
                        "No school restriction or active pickup requirement applies."));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void returnsOnlyLinkedChildAndItsActiveRuleSnapshot() {
        Organization organization = organization();
        User parent = user(parentId);
        Branch branch = Branch.builder()
                .id(branchId)
                .organization(organization)
                .timezone("UTC")
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        ParentStudentMapping mapping = mapping(parent, student);
        GatePolicyRule rule = GatePolicyRule.builder()
                .id(UUID.randomUUID())
                .reason("Family schedule")
                .expression(Map.of("schemaVersion", 2, "root", Map.of("type", "WEEKDAY", "values", List.of(1))))
                .build();
        GatePolicyRuleStudent snapshot = GatePolicyRuleStudent.builder()
                .organizationId(organizationId)
                .rule(rule)
                .studentProfile(student)
                .build();
        UUID restrictionId = UUID.randomUUID();
        GatePolicyRule restriction = GatePolicyRule.builder()
                .id(restrictionId)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .category(GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .reason("School event in progress")
                .build();
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(mapping));
        when(parentMappingRepository.findByStudentIdsAndOrganization(List.of(studentId), organizationId))
                .thenReturn(List.of(mapping));
        when(ruleRepository.findActiveParentPickupPreferences(organizationId, parentId))
                .thenReturn(List.of(rule));
        when(ruleStudentRepository.findAllByOrganizationIdAndRule_IdIn(organizationId, List.of(rule.getId())))
                .thenReturn(List.of(snapshot));
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(organizationId, studentId))
                .thenReturn(Optional.empty());
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(restriction));
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                        false, false, true, false, List.of(restrictionId),
                        "Restricted to leave by School"));

        ParentPickupPreferencesResponse response = service.getParentPickupPreferences(parentId);

        assertThat(response.children()).hasSize(1);
        ParentPickupPreferencesResponse.ChildPreference child = response.children().getFirst();
        assertThat(child.studentProfileId()).isEqualTo(studentId);
        assertThat(child.canManage()).isTrue();
        assertThat(child.pickupRequired()).isTrue();
        assertThat(child.effectivePickupRequired()).isFalse();
        assertThat(child.policyEvaluationAvailable()).isTrue();
        assertThat(child.ordinaryReleaseBlocked()).isTrue();
        assertThat(child.schoolRestrictionReason()).isEqualTo("School event in progress");
        assertThat(child.rules()).singleElement().satisfies(preferenceRule -> {
            assertThat(preferenceRule.ruleId()).isEqualTo(rule.getId());
            assertThat(preferenceRule.reason()).isEqualTo("Family schedule");
        });
    }

    @Test
    void blocksPreferenceMutationWhenCurrentSchoolRestrictionMatches() {
        Organization organization = organization();
        User parent = user(parentId);
        Branch branch = Branch.builder()
                .id(branchId)
                .organization(organization)
                .timezone("UTC")
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .firstName("Maya")
                .lastName("Learner")
                .dateOfBirth(LocalDate.of(2015, 1, 1))
                .build();
        ParentStudentMapping mapping = mapping(parent, student);
        UUID restrictionId = UUID.randomUUID();
        GatePolicyRule restriction = GatePolicyRule.builder()
                .id(restrictionId)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .category(GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .reason("School event in progress")
                .build();
        when(bulkOperationRepository.findForUpdateByOrganization_IdAndOperationId(
                eq(organizationId), any())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId))
                .thenReturn(Optional.of(student));
        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(studentId)))
                .thenReturn(List.of(mapping));
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, studentId)).thenReturn(Optional.empty());
        when(gatePolicyEvaluator.previewExpressionForStudent(any(), any(), any())).thenReturn(true);
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                        false, false, true, false, List.of(restrictionId),
                        "Restricted to leave by School"));
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(restriction));

        assertThatThrownBy(() -> service.updateParentPreferences(parentId,
                new ParentPickupPreferenceRequest(
                        UUID.randomUUID(),
                        true,
                        List.of(studentId),
                        "Family schedule",
                        null,
                        null,
                        Map.of("schemaVersion", 2, "root", Map.of("type", "WEEKDAY", "values", List.of(1, 2))))))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining(
                        "PICKUP_PREFERENCE_RESTRICTION_CONFLICT:Maya Learner: School event in progress");

        verify(ruleRepository, org.mockito.Mockito.never()).saveAndFlush(any(GatePolicyRule.class));
    }

    @Test
    void blocksDisablingPreferenceWhileCurrentSchoolRestrictionMatches() {
        Organization organization = organization();
        User parent = user(parentId);
        Branch branch = Branch.builder()
                .id(branchId)
                .organization(organization)
                .timezone("UTC")
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        ParentStudentMapping mapping = mapping(parent, student);
        UUID restrictionId = UUID.randomUUID();
        GatePolicyRule restriction = GatePolicyRule.builder()
                .id(restrictionId)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .category(GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .reason("School event in progress")
                .build();
        when(bulkOperationRepository.findForUpdateByOrganization_IdAndOperationId(
                eq(organizationId), any())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId))
                .thenReturn(Optional.of(student));
        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(studentId)))
                .thenReturn(List.of(mapping));
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, studentId)).thenReturn(Optional.empty());
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                        false, false, true, false, List.of(restrictionId),
                        "Restricted to leave by School"));
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(restriction));

        assertThatThrownBy(() -> service.updateParentPreferences(parentId,
                new ParentPickupPreferenceRequest(
                        UUID.randomUUID(),
                        false,
                        List.of(studentId),
                        "Disable pickup preference",
                        null,
                        null,
                        Map.of("schemaVersion", 2, "root", Map.of("type", "WEEKDAY", "values", List.of(1, 2))))))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining(
                        "PICKUP_PREFERENCE_RESTRICTION_CONFLICT:this child: School event in progress");

        verify(ruleStudentRepository, org.mockito.Mockito.never()).deleteAll(any());
    }

    @Test
    void relationshipRequiringReconciliationCannotBeManaged() {
        Organization organization = organization();
        User parent = user(parentId);
        User otherParent = user(UUID.randomUUID());
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .build();
        ParentStudentMapping parentMapping = mapping(parent, student);
        ParentStudentMapping otherMapping = mapping(otherParent, student);
        GateParentRelationshipReconciliation reconciliation = GateParentRelationshipReconciliation.builder()
                .organization(organization)
                .studentProfile(student)
                .status(GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS)
                .build();
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(parentMapping));
        when(parentMappingRepository.findByStudentIdsAndOrganization(List.of(studentId), organizationId))
                .thenReturn(List.of(parentMapping, otherMapping));
        when(ruleRepository.findActiveParentPickupPreferences(organizationId, parentId)).thenReturn(List.of());
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(organizationId, studentId))
                .thenReturn(Optional.of(reconciliation));

        ParentPickupPreferencesResponse response = service.getParentPickupPreferences(parentId);

        assertThat(response.children()).singleElement().satisfies(child -> {
            assertThat(child.canManage()).isFalse();
            assertThat(child.pickupRequired()).isFalse();
            assertThat(child.effectivePickupRequired()).isFalse();
        });
    }

    @Test
    void listsOnlyActiveBranchParentIssuesWithEligibleParentCandidates() {
        Organization organization = organization();
        Branch branch = Branch.builder().id(branchId).organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .firstName("Alex")
                .lastName("Student")
                .admissionNumber("A-10")
                .build();
        GateParentRelationshipReconciliation unresolved =
                GateParentRelationshipReconciliation.builder()
                        .organization(organization)
                        .studentProfile(student)
                        .status(GateParentRelationshipStatus.ZERO_PARENT_LINK)
                        .updatedAt(Instant.parse("2026-12-30T10:00:00Z"))
                        .build();
        User candidate = user(parentId);
        when(studentProfileRepository.findParentRelationshipIssues(
                eq(organizationId), eq(branchId), any(), any()))
                .thenReturn(new PageImpl<>(List.of(student)));
        when(reconciliationRepository.findAllByOrganization_IdAndStudentProfile_IdInAndStatusIn(
                organizationId,
                List.of(studentId),
                List.of(
                        GateParentRelationshipStatus.ZERO_PARENT_LINK,
                        GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS)))
                .thenReturn(List.of(unresolved));
        when(userRepository.findActiveParentCandidatesByOrganizationAndBranch(organizationId, branchId))
                .thenReturn(List.of(candidate));

        var result = service.listParentRelationshipReconciliations(PageRequest.of(0, 20));

        assertThat(result.getContent()).singleElement().satisfies(item -> {
            assertThat(item.studentProfileId()).isEqualTo(studentId);
            assertThat(item.status()).isEqualTo(GateParentRelationshipStatus.ZERO_PARENT_LINK);
            assertThat(item.candidates()).singleElement().satisfies(parent -> {
                assertThat(parent.userId()).isEqualTo(parentId);
                assertThat(parent.firstName()).isEqualTo(candidate.getFirstName());
            });
        });
    }

    @Test
    void rejectsLinkingAStudentToAUserWithoutAnActiveParentRole() {
        Organization organization = organization();
        Branch branch = Branch.builder().id(branchId).organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(parentMappingRepository.findByStudentIdsAndOrganization(List.of(studentId), organizationId))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.resolveParentRelationship(
                studentId,
                new ParentRelationshipReconciliationRequest(parentId, "Correct parent account"),
                parentId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Choose an active parent account");
    }

    @Test
    void resolvesAnUnlinkedStudentOnlyToAnActiveParentInTheCurrentBranch() {
        Organization organization = organization();
        Branch branch = Branch.builder().id(branchId).organization(organization).build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(parentMappingRepository.findByStudentIdsAndOrganization(List.of(studentId), organizationId))
                .thenReturn(List.of());
        when(userRoleAssignmentRepository.hasActiveParentRoleInBranch(parentId, organizationId, branchId))
                .thenReturn(true);
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(organizationId, studentId))
                .thenReturn(Optional.empty());
        when(reconciliationRepository.saveAndFlush(any(GateParentRelationshipReconciliation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        GateParentRelationshipReconciliation resolved = service.resolveParentRelationship(
                studentId,
                new ParentRelationshipReconciliationRequest(parentId, "Confirmed with the parent"),
                parentId);

        assertThat(resolved.getStatus()).isEqualTo(GateParentRelationshipStatus.RESOLVED);
        assertThat(resolved.getResolvedParentUser().getId()).isEqualTo(parentId);
        verify(parentMappingRepository).save(any(ParentStudentMapping.class));
    }

    @Test
    void cannotResolveAStudentOutsideTheActiveBranch() {
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                studentId, branchId, organizationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveParentRelationship(
                studentId,
                new ParentRelationshipReconciliationRequest(parentId, "Confirmed with the parent"),
                parentId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Student not found");
    }

    @Test
    void readsOnlyAnActiveSchoolPickupRuleTargetingThisStudent() {
        Organization organization = organization();
        Branch branch = Branch.builder()
                .id(branchId)
                .organization(organization)
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        GatePolicyRule schoolRule = GatePolicyRule.builder()
                .id(UUID.randomUUID())
                .scope(GatePolicyRuleScope.BRANCH)
                .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .status(GatePolicyRuleStatus.ACTIVE)
                .reason("School safety decision")
                .build();
        GatePolicyRuleTarget target = GatePolicyRuleTarget.builder()
                .organizationId(organizationId)
                .rule(schoolRule)
                .targetType(GatePolicyRuleTargetType.STUDENT)
                .targetId(studentId)
                .build();
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(ruleRepository.findActiveForScope(organizationId, branchId)).thenReturn(List.of(schoolRule));
        when(targetRepository.findAllByOrganizationIdAndRule_Id(organizationId, schoolRule.getId()))
                .thenReturn(List.of(target));
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.REQUIRE_PICKUP,
                        false, true, false, false, List.of(),
                        "An active pickup requirement applies."));

        var response = service.getStudentPickupRequirement(studentId);

        assertThat(response.required()).isTrue();
        assertThat(response.effectivePickupRequired()).isTrue();
        assertThat(response.policyEvaluationAvailable()).isTrue();
        assertThat(response.ruleId()).isEqualTo(schoolRule.getId());
        assertThat(response.reason()).isEqualTo("School safety decision");
    }

    @Test
    void disablingARestrictionPersistsDisabledStatusAndAuditReason() {
        Organization organization = organization();
        UUID ruleId = UUID.randomUUID();
        GatePolicyRule rule = GatePolicyRule.builder()
                .id(ruleId)
                .organization(organization)
                .category(GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .status(GatePolicyRuleStatus.ACTIVE)
                .build();
        when(ruleRepository.findById(ruleId)).thenReturn(Optional.of(rule));

        service.disableDismissalRestriction(ruleId, "Restriction no longer needed", parentId);

        assertThat(rule.getStatus()).isEqualTo(GatePolicyRuleStatus.DISABLED);
        verify(ruleRepository).save(rule);
        verify(ruleHistoryRepository).save(argThat(history ->
                history.getAction() == GatePolicyHistoryAction.DISABLED
                        && history.getReason().equals("Restriction no longer needed")));
    }

    @Test
    void reportsOffWhenNoActiveStudentLevelSchoolRequirementExists() {
        Organization organization = organization();
        Branch branch = Branch.builder()
                .id(branchId)
                .organization(organization)
                .build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .build();
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(ruleRepository.findActiveForScope(organizationId, branchId)).thenReturn(List.of());

        var response = service.getStudentPickupRequirement(studentId);

        assertThat(response.required()).isFalse();
        assertThat(response.ruleId()).isNull();
    }

    @Test
    void enablingUpdatedPreferenceReplacesOnlySelectedChildrenSnapshots() {
        Organization organization = organization();
        User parent = user(parentId);
        StudentProfile selectedStudent = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(Branch.builder()
                        .id(branchId)
                        .organization(organization)
                        .timezone("UTC")
                        .build())
                .build();
        UUID otherStudentId = UUID.randomUUID();
        StudentProfile otherStudent = StudentProfile.builder()
                .id(otherStudentId)
                .organization(organization)
                .build();
        ParentStudentMapping mapping = mapping(parent, selectedStudent);
        GatePolicyRule existingRule = GatePolicyRule.builder()
                .id(UUID.randomUUID())
                .authoritySource(GatePolicyRuleAuthority.PARENT)
                .parentUser(parent)
                .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                .status(GatePolicyRuleStatus.ACTIVE)
                .build();
        GatePolicyRuleStudent selectedSnapshot = GatePolicyRuleStudent.builder()
                .organizationId(organizationId)
                .rule(existingRule)
                .studentProfile(selectedStudent)
                .build();
        GatePolicyRuleStudent otherSnapshot = GatePolicyRuleStudent.builder()
                .organizationId(organizationId)
                .rule(existingRule)
                .studentProfile(otherStudent)
                .build();
        when(bulkOperationRepository.findForUpdateByOrganization_IdAndOperationId(
                eq(organizationId), any())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId))
                .thenReturn(Optional.of(selectedStudent));
        when(parentMappingRepository.findAllByStudentProfileIdIn(List.of(studentId)))
                .thenReturn(List.of(mapping));
        when(reconciliationRepository.findByOrganization_IdAndStudentProfile_Id(
                organizationId, studentId)).thenReturn(Optional.empty());
        when(ruleRepository.findActiveForScope(organizationId, branchId))
                .thenReturn(List.of(existingRule));
        when(ruleStudentRepository.findAllByOrganizationIdAndRule_Id(organizationId, existingRule.getId()))
                .thenReturn(List.of(selectedSnapshot, otherSnapshot), List.of(otherSnapshot));
        when(ruleRepository.saveAndFlush(any(GatePolicyRule.class))).thenAnswer(invocation -> {
            GatePolicyRule saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(ruleStudentRepository.saveAndFlush(any(GatePolicyRuleStudent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(bulkOperationRepository.save(any(GatePolicyBulkOperation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateParentPreferences(parentId, new ParentPickupPreferenceRequest(
                UUID.randomUUID(),
                true,
                List.of(studentId),
                "Updated family schedule",
                null,
                null,
                Map.of("schemaVersion", 2, "root", Map.of("type", "WEEKDAY", "values", List.of(1, 2)))));

        verify(ruleStudentRepository).deleteAll(List.of(selectedSnapshot));
        assertThat(existingRule.getStatus()).isEqualTo(GatePolicyRuleStatus.ACTIVE);
        verify(ruleRepository).saveAndFlush(any(GatePolicyRule.class));
        verify(ruleRepository, org.mockito.Mockito.never()).save(existingRule);
    }

    private Organization organization() {
        return Organization.builder().id(organizationId).name("Test School").slug("test-school").build();
    }

    private User user(UUID id) {
        User user = new User();
        user.setId(id);
        user.setOrganization(organization());
        user.setIsActive(true);
        return user;
    }

    private ParentStudentMapping mapping(User parent, StudentProfile student) {
        return ParentStudentMapping.builder()
                .organizationId(organizationId)
                .parent(parent)
                .studentProfile(student)
                .build();
    }
}
