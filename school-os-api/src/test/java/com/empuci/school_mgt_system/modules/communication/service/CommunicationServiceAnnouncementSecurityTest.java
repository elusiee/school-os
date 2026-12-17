package com.empuci.school_mgt_system.modules.communication.service;

import com.empuci.school_mgt_system.common.notification.TemplateVariableCatalog;
import com.empuci.school_mgt_system.common.notification.TemplateVariableRenderer;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.communication.dto.AnnouncementRequest;
import com.empuci.school_mgt_system.modules.communication.dto.AnnouncementResponse;
import com.empuci.school_mgt_system.modules.communication.entity.Announcement;
import com.empuci.school_mgt_system.modules.communication.entity.AnnouncementStatus;
import com.empuci.school_mgt_system.modules.communication.repository.AnnouncementRepository;
import com.empuci.school_mgt_system.modules.communication.repository.MessageRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CommunicationServiceAnnouncementSecurityTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private final AnnouncementRepository announcements = mock(AnnouncementRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final AuditService audit = mock(AuditService.class);
    private final TemplateVariableRenderer renderer = mock(TemplateVariableRenderer.class);
    private final TemplateVariableCatalog catalog = mock(TemplateVariableCatalog.class);

    private CommunicationService service;
    private Organization organization;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(orgId);
        organization = mock(Organization.class);
        when(organization.getId()).thenReturn(orgId);

        User actor = mock(User.class);
        when(actor.getId()).thenReturn(userId);
        when(actor.getOrganization()).thenReturn(organization);
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        when(renderer.buildSystemVariables(any(), any(), any(), any())).thenReturn(Map.of());
        when(renderer.mergeVariables(any(), any())).thenReturn(Map.of());
        when(renderer.renderText(any(), any())).thenAnswer(i -> i.getArgument(0));
        when(announcements.save(any(Announcement.class))).thenAnswer(i -> i.getArgument(0));

        service = new CommunicationService(announcements, messages, users, branches,
                authorization, security, audit, renderer, catalog);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void sqlLikeTextIsStoredAndReturnedLiterally() {
        String attack = "John Doe' AND '1'='1' --";
        AnnouncementRequest request = new AnnouncementRequest(attack, "Body", null, Map.of());

        AnnouncementResponse response = service.create(request);

        assertEquals(attack, response.title());
        ArgumentCaptor<Announcement> captor = ArgumentCaptor.forClass(Announcement.class);
        verify(announcements).save(captor.capture());
        assertEquals(attack, captor.getValue().getTitle());
    }

    @Test
    void listPassesViewerRolesAndDoesNotGrantManagerVisibility() {
        when(authorization.getUserRoles(userId, orgId, null)).thenReturn(Set.of("SCHOOL_OWNER"));
        when(authorization.hasPermission(any(), any(), any(), anyString())).thenReturn(false);
        PageRequest pageable = PageRequest.of(0, 20);
        when(announcements.findVisible(any(), any(), any(), any(), anyBoolean(), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.list(pageable);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> roles = ArgumentCaptor.forClass(Collection.class);
        verify(announcements).findVisible(eq(orgId), isNull(), eq(userId), roles.capture(),
                eq(false), eq(AnnouncementStatus.PUBLISHED), eq(pageable));
        assertTrue(roles.getValue().contains("SCHOOL_OWNER"));
    }

    @Test
    void anotherUsersDraftIsNotReadable() {
        User other = mock(User.class);
        when(other.getId()).thenReturn(UUID.randomUUID());
        Announcement draft = new Announcement();
        draft.setId(UUID.randomUUID());
        draft.setOrganization(organization);
        draft.setCreatedBy(other);
        draft.setStatus(AnnouncementStatus.DRAFT);
        draft.setAudienceRole("SCHOOL_OWNER");
        when(announcements.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(authorization.getUserRoles(userId, orgId)).thenReturn(Set.of("SCHOOL_OWNER"));
        when(authorization.hasPermission(any(), any(), any(), anyString())).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.get(draft.getId()));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void updateRendersPlaceholdersJustLikeCreate() {
        Announcement draft = new Announcement();
        draft.setId(UUID.randomUUID());
        draft.setOrganization(organization);
        User actor = mock(User.class);
        when(actor.getId()).thenReturn(userId);
        draft.setCreatedBy(actor);
        draft.setStatus(AnnouncementStatus.DRAFT);
        when(announcements.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(renderer.renderText(any(), any())).thenAnswer(i -> "Rendered " + i.getArgument(0));

        service.update(draft.getId(), new AnnouncementRequest("{{school_name}}", "{{body}}", null, Map.of()));

        assertEquals("Rendered {{school_name}}", draft.getTitle());
        assertEquals("Rendered {{body}}", draft.getBody());
    }
}
