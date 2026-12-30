package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupPreferencesResponse;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipReconciliation;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleStudent;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .organization(organization)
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

        ParentPickupPreferencesResponse response = service.getParentPickupPreferences(parentId);

        assertThat(response.children()).hasSize(1);
        ParentPickupPreferencesResponse.ChildPreference child = response.children().getFirst();
        assertThat(child.studentProfileId()).isEqualTo(studentId);
        assertThat(child.canManage()).isTrue();
        assertThat(child.pickupRequired()).isTrue();
        assertThat(child.effectivePickupRequired()).isFalse();
        assertThat(child.policyEvaluationAvailable()).isTrue();
        assertThat(child.rules()).singleElement().satisfies(preferenceRule -> {
            assertThat(preferenceRule.ruleId()).isEqualTo(rule.getId());
            assertThat(preferenceRule.reason()).isEqualTo("Family schedule");
        });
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
