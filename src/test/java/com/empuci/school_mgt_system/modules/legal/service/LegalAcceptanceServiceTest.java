package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.legal.entity.LegalAcceptance;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocument;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import com.empuci.school_mgt_system.modules.legal.repository.LegalAcceptanceRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentVersionRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class LegalAcceptanceServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private LegalDocumentRepository documents;
    private LegalDocumentVersionRepository versions;
    private LegalAcceptanceRepository acceptances;
    private AuthorizationService authorization;
    private LegalAcceptanceService service;

    @BeforeEach
    void setUp() {
        documents = mock(LegalDocumentRepository.class);
        versions = mock(LegalDocumentVersionRepository.class);
        acceptances = mock(LegalAcceptanceRepository.class);
        authorization = mock(AuthorizationService.class);
        SecurityContextHelper security = mock(SecurityContextHelper.class);
        when(security.getAuthenticatedUser()).thenReturn(new AuthenticatedUser(userId, orgId, "u@school.test"));
        service = new LegalAcceptanceService(documents, versions, acceptances, mock(OrganizationRepository.class),
                mock(UserRepository.class), authorization, security);
        when(acceptances.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private LegalDocumentVersion live(AcceptanceScope scope, boolean requires) {
        LegalDocument d = new LegalDocument();
        d.setId(UUID.randomUUID());
        d.setDocKey("SOME_DOC");
        d.setTitle("Some doc");
        d.setAcceptanceScope(scope);
        d.setRequiresAcceptance(requires);
        LegalDocumentVersion v = new LegalDocumentVersion();
        v.setId(UUID.randomUUID());
        v.setDocumentId(d.getId());
        v.setVersionLabel("1.0");
        v.setStatus(VersionStatus.PUBLISHED);
        v.setContentHash("hash123");
        when(versions.findById(v.getId())).thenReturn(Optional.of(v));
        when(documents.findById(d.getId())).thenReturn(Optional.of(d));
        return v;
    }

    @Test
    void aUserAcceptsAUserDocumentAndTheEvidenceIsRecorded() {
        LegalDocumentVersion v = live(AcceptanceScope.USER, true);

        service.accept(v.getId(), "203.0.113.9", "Mozilla/5.0");

        ArgumentCaptor<LegalAcceptance> saved = ArgumentCaptor.forClass(LegalAcceptance.class);
        verify(acceptances).saveAndFlush(saved.capture());
        assertEquals(userId, saved.getValue().getUserId());
        assertEquals(orgId, saved.getValue().getOrganizationId());       // from the session
        assertEquals("hash123", saved.getValue().getContentHash());
        assertEquals("203.0.113.9", saved.getValue().getIpAddress());
        assertEquals(AcceptanceScope.USER, saved.getValue().getScope());
    }

    @Test
    void aSchoolAgreementNeedsThePermissionToAcceptForTheSchool() {
        LegalDocumentVersion v = live(AcceptanceScope.ORGANIZATION, true);
        when(authorization.hasOrganizationPermission(eq(userId), eq(orgId), any(), eq("LEGAL_ACCEPT"))).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.accept(v.getId(), "1.2.3.4", "ua"));
        verify(acceptances, never()).saveAndFlush(any());
    }

    @Test
    void anAuthorisedUserAcceptsForTheWholeSchool() {
        LegalDocumentVersion v = live(AcceptanceScope.ORGANIZATION, true);
        when(authorization.hasOrganizationPermission(eq(userId), eq(orgId), any(), eq("LEGAL_ACCEPT"))).thenReturn(true);

        service.accept(v.getId(), "1.2.3.4", "ua");

        ArgumentCaptor<LegalAcceptance> saved = ArgumentCaptor.forClass(LegalAcceptance.class);
        verify(acceptances).saveAndFlush(saved.capture());
        assertEquals(AcceptanceScope.ORGANIZATION, saved.getValue().getScope());
    }

    @Test
    void onlyTheCurrentVersionCanBeAccepted() {
        LegalDocumentVersion v = live(AcceptanceScope.USER, true);
        v.setStatus(VersionStatus.RETIRED);

        assertThrows(ConflictException.class, () -> service.accept(v.getId(), "1.2.3.4", "ua"));
        verify(acceptances, never()).saveAndFlush(any());
    }

    @Test
    void aDocumentThatDoesNotRequireAcceptanceCannotBeAccepted() {
        LegalDocumentVersion v = live(AcceptanceScope.NONE, false);

        assertThrows(IllegalArgumentException.class, () -> service.accept(v.getId(), "1.2.3.4", "ua"));
    }

    @Test
    void acceptingTwiceReturnsTheExistingRecordWithoutADuplicate() {
        LegalDocumentVersion v = live(AcceptanceScope.USER, true);
        LegalAcceptance already = new LegalAcceptance();
        already.setId(UUID.randomUUID());
        already.setVersionId(v.getId());
        already.setUserId(userId);
        already.setOrganizationId(orgId);
        already.setScope(AcceptanceScope.USER);
        when(acceptances.findByVersionIdAndUserIdAndScope(v.getId(), userId, AcceptanceScope.USER))
                .thenReturn(Optional.of(already));

        var response = service.accept(v.getId(), "1.2.3.4", "ua");

        assertEquals(already.getId(), response.id());
        verify(acceptances, never()).saveAndFlush(any());
    }
}
