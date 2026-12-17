package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.notification.dto.AnnouncementAction;
import com.empuci.school_mgt_system.common.notification.dto.AttachmentPayload;
import com.empuci.school_mgt_system.common.notification.dto.GlobalDispatchRequest;
import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementAttachment;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Announcement attachments must be validated and scanned before their bytes are persisted. */
class AnnouncementBroadcastAttachmentTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID broadcastId = UUID.randomUUID();
    private final byte[] pdf = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

    private final AnnouncementBroadcastRepository broadcastRepository = mock(AnnouncementBroadcastRepository.class);
    private final AnnouncementDeliveryRepository deliveryRepository = mock(AnnouncementDeliveryRepository.class);
    private final AnnouncementAttachmentRepository attachmentRepository = mock(AnnouncementAttachmentRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TemplateVariableRenderer renderer = mock(TemplateVariableRenderer.class);
    private final TemplateVariableCatalog catalog = mock(TemplateVariableCatalog.class);
    private final VirusScanner virusScanner = mock(VirusScanner.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);

    private AnnouncementBroadcastService service;
    private AnnouncementBroadcast saved;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(orgId);

        Organization organization = mock(Organization.class);
        User sender = mock(User.class);
        when(sender.getId()).thenReturn(userId);
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndId(orgId, userId)).thenReturn(Optional.of(sender));
        when(renderer.buildSystemVariables(any(), any(), any(), any())).thenReturn(Map.of());
        when(renderer.mergeVariables(any(), any())).thenReturn(Map.of());
        when(renderer.renderText(any(), any())).thenAnswer(i -> i.getArgument(0));
        when(authorizationService.hasOrganizationPermission(
                userId, orgId, null, "ANNOUNCEMENT_PUBLISH")).thenReturn(true);

        service = new AnnouncementBroadcastService(
                broadcastRepository, deliveryRepository, attachmentRepository,
                organizationRepository, branchRepository, userRepository,
                renderer, catalog, new AnnouncementAttachmentValidator(), virusScanner, authorizationService);

        when(broadcastRepository.save(any(AnnouncementBroadcast.class))).thenAnswer(invocation -> {
            saved = invocation.getArgument(0);
            if (saved.getId() == null) saved.setId(broadcastId);
            return saved;
        });
        when(broadcastRepository.findVisibleBroadcast(eq(broadcastId), eq(orgId), isNull()))
                .thenAnswer(i -> Optional.of(saved));
        when(attachmentRepository.save(any(AnnouncementAttachment.class))).thenAnswer(i -> i.getArgument(0));
        when(deliveryRepository.countByStatusForBroadcasts(any())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private GlobalDispatchRequest request() {
        return new GlobalDispatchRequest(
                List.of("ROLE:ALL_EMAIL"),
                MessageChannel.EMAIL,
                "Title",
                "Body",
                null,
                Map.of(),
                Map.of(),
                AnnouncementAction.SAVE_DRAFT,
                List.of(new AttachmentPayload("notice.pdf",
                        Base64.getEncoder().encodeToString(pdf),
                        "text/html")),
                null);
    }

    @Test
    void cleanAttachmentIsScannedBeforePersistenceAndClientTypeIsIgnored() {
        service.create(orgId, userId, null, request());

        InOrder order = inOrder(virusScanner, attachmentRepository);
        order.verify(virusScanner).assertClean(any(byte[].class));
        order.verify(attachmentRepository).save(any(AnnouncementAttachment.class));

        ArgumentCaptor<AnnouncementAttachment> captor = ArgumentCaptor.forClass(AnnouncementAttachment.class);
        verify(attachmentRepository).save(captor.capture());
        assertEquals("notice.pdf", captor.getValue().getFileName());
        assertEquals("application/pdf", captor.getValue().getContentType());
        assertArrayEquals(pdf, captor.getValue().getContent());
    }

    @Test
    void branchScopedPublisherCannotTargetAllOrganizationRecipients() {
        UUID branchId = UUID.randomUUID();
        when(authorizationService.hasOrganizationPermission(
                userId, orgId, null, "ANNOUNCEMENT_PUBLISH")).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(orgId, userId, branchId, request()));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(broadcastRepository, never()).save(any(AnnouncementBroadcast.class));
    }

    @Test
    void branchScopedPublisherCannotSendAnExistingAllOrganizationDraft() {
        UUID branchId = UUID.randomUUID();
        AnnouncementBroadcast broadcast = mock(AnnouncementBroadcast.class);
        when(broadcastRepository.findVisibleBroadcast(broadcastId, orgId, branchId))
                .thenReturn(Optional.of(broadcast));
        when(broadcast.getRecipientTokens()).thenReturn(List.of("ROLE:ALL_EMAIL"));
        when(broadcast.getDispatchStatus()).thenReturn(AnnouncementBroadcast.BroadcastStatus.DRAFT);
        when(authorizationService.hasOrganizationPermission(
                userId, orgId, null, "ANNOUNCEMENT_PUBLISH")).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.send(orgId, userId, branchId, broadcastId));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    }

    @Test
    void infectedAttachmentIsRejectedBeforePersistence() {
        doThrow(new IllegalArgumentException("malware signature"))
                .when(virusScanner).assertClean(any(byte[].class));

        assertThrows(IllegalArgumentException.class, () -> service.create(orgId, userId, null, request()));
        verify(attachmentRepository, never()).save(any());
    }

    @Test
    void unavailableScannerFailsClosedBeforePersistence() {
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "scanner down"))
                .when(virusScanner).assertClean(any(byte[].class));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(orgId, userId, null, request()));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verify(attachmentRepository, never()).save(any());
    }
}
