package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.modules.academic.dto.request.TermCreateRequest;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cache.CacheManager;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AcademicServiceTermTest {

    @Mock private AcademicSessionRepository sessionRepository;
    @Mock private CacheManager cacheManager;
    @Mock private TermRepository termRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private AcademicSessionRepository academicSessionRepository;
    @Mock private AuditService audit;
    @Mock private SecurityContextHelper securityHelper;
    @Mock private UserRepository userRepository;

    private AcademicService service;
    private UUID orgId;
    private UUID sessionId;

    @BeforeEach
    void setUp() {
        service = new AcademicService(sessionRepository, cacheManager, termRepository, organizationRepository,
                academicSessionRepository, audit, securityHelper, userRepository);
        orgId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(UUID.randomUUID());
        when(userRepository.findById(any(UUID.class))).thenAnswer(inv -> {
            User user = new User();
            Organization org = new Organization();
            org.setId(orgId);
            user.setOrganization(org);
            return Optional.of(user);
        });
    }

    @AfterEach
    void tearDown() { TenantContext.clear(); }

    private AcademicSession session() {
        Organization org = new Organization();
        org.setId(orgId);
        return AcademicSession.builder().id(sessionId).organization(org).name("2026/2027").build();
    }

    @Test
    void createTermDemotesThePreviousActiveTerm() {
        when(academicSessionRepository.findByIdAndOrganizationId(sessionId, orgId)).thenReturn(Optional.of(session()));
        when(sessionRepository.findByIdAndOrganizationId(sessionId, orgId)).thenReturn(Optional.of(session()));
        when(termRepository.demoteActiveTerms(sessionId)).thenReturn(1);
        when(termRepository.save(any(Term.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.createTerm(sessionId,
                new TermCreateRequest("First Term", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 12, 15), 1));

        verify(termRepository).demoteActiveTerms(sessionId);
        assertThat(response.status()).isEqualTo(TermStatus.ACTIVE);
    }

    @Test
    void activateTermDemotesCurrentAndActivatesTarget() {
        AcademicSession session = session();
        Term term = Term.builder().id(UUID.randomUUID()).name("Second Term").status(TermStatus.SOFT_LOCKED)
                .academicSession(session).sequence(2).startDate(LocalDate.of(2027, 1, 1)).endDate(LocalDate.of(2027, 4, 15)).build();
        when(termRepository.findById(term.getId())).thenReturn(Optional.of(term));
        when(sessionRepository.findByIdAndOrganizationId(sessionId, orgId)).thenReturn(Optional.of(session));
        when(termRepository.demoteActiveTerms(sessionId)).thenReturn(1);
        when(termRepository.save(term)).thenReturn(term);

        var response = service.activateTerm(term.getId());

        verify(termRepository).demoteActiveTerms(sessionId);
        assertThat(response.status()).isEqualTo(TermStatus.ACTIVE);
    }

    @Test
    void restoreTermReturnsArchivedTermAsSoftLocked() {
        AcademicSession session = session();
        Term term = Term.builder().id(UUID.randomUUID()).name("Old Term").status(TermStatus.ARCHIVED)
                .academicSession(session).sequence(1).startDate(LocalDate.of(2026, 1, 1)).endDate(LocalDate.of(2026, 4, 15)).build();
        when(termRepository.findById(term.getId())).thenReturn(Optional.of(term));
        when(sessionRepository.findByIdAndOrganizationId(sessionId, orgId)).thenReturn(Optional.of(session));
        when(termRepository.save(term)).thenReturn(term);

        var response = service.restoreTerm(term.getId());

        verify(termRepository, never()).demoteActiveTerms(any());
        assertThat(response.status()).isEqualTo(TermStatus.SOFT_LOCKED);
    }
}
