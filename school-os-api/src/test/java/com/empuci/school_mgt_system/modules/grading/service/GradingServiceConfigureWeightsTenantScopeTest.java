package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.grading.dto.AssessmentItem;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigCreateRequest;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ScoreOverrideLogRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GradingServiceConfigureWeightsTenantScopeTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final UUID OTHER_SESSION_ID = UUID.randomUUID();
    private static final UUID TERM_ID = UUID.randomUUID();
    private static final UUID CLASS_ID = UUID.randomUUID();
    private static final UUID SUBJECT_ID = UUID.randomUUID();

    @Mock private AssessmentConfigRepository configRepository;
    @Mock private StudentScoreRepository scoreRepository;
    @Mock private ScoreOverrideLogRepository overrideLogRepository;
    @Mock private TermRepository termRepository;
    @Mock private StudentProfileRepository studentRepository;
    @Mock private AcademicSessionRepository academicSessionRepository;
    @Mock private ClassSectionRepository classSectionRepository;
    @Mock private ClassesRepository classesRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private UserRepository userRepository;
    @Mock private SecurityContextHelper securityHelper;
    @Mock private AuthorizationService authorizationService;
    @Mock private ReportCardService reportCardService;

    @InjectMocks private GradingService gradingService;

    private AcademicSession currentSession;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        BranchContext.setBranchId(BRANCH_ID);
        currentSession = mock(AcademicSession.class);
        lenient().when(currentSession.getId()).thenReturn(SESSION_ID);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.getAccessibleResourceIds(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "ASSESSMENT_CONFIG_MANAGE", ResourceType.ASSESSMENT_CONFIG))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(ORGANIZATION_ID))
                .thenReturn(Optional.of(currentSession));
    }

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void rejectsTermOwnedByAnotherOrganization() {
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORGANIZATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gradingService.configureWeights(BRANCH_ID, request()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Term not found");

        verify(classesRepository, never()).findByIdAndOrganizationId(any(), any());
    }

    @Test
    void rejectsClassOwnedByAnotherOrganization() {
        Term term = termIn(SESSION_ID);
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(term));
        when(classesRepository.findByIdAndOrganizationId(CLASS_ID, ORGANIZATION_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> gradingService.configureWeights(BRANCH_ID, request()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Class not found");

        verify(branchRepository, never()).findByIdAndOrganizationId(any(), any());
    }

    @Test
    void rejectsTermFromNonCurrentAcademicSession() {
        Term term = termIn(OTHER_SESSION_ID);
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(term));

        assertThatThrownBy(() -> gradingService.configureWeights(BRANCH_ID, request()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("current academic session");

        verify(classesRepository, never()).findByIdAndOrganizationId(any(), any());
    }

    @Test
    void rejectsBranchOwnedByAnotherOrganization() {
        Term term = termIn(SESSION_ID);
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(term));
        when(classesRepository.findByIdAndOrganizationId(CLASS_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(mock(Classes.class)));
        when(branchRepository.findByIdAndOrganizationId(BRANCH_ID, ORGANIZATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gradingService.configureWeights(BRANCH_ID, request()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Branch not found");
    }

    private Term termIn(UUID sessionId) {
        AcademicSession session = mock(AcademicSession.class);
        when(session.getId()).thenReturn(sessionId);
        Term term = mock(Term.class);
        when(term.getAcademicSession()).thenReturn(session);
        return term;
    }

    private AssessmentConfigCreateRequest request() {
        return new AssessmentConfigCreateRequest(TERM_ID, CLASS_ID, SUBJECT_ID, null,
                List.of(new AssessmentItem("Test", new BigDecimal("100.00"),
                        new BigDecimal("100.00"), 1)));
    }
}
