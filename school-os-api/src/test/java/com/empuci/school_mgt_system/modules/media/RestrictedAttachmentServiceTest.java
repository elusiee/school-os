package com.empuci.school_mgt_system.modules.media;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachment;
import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachmentAccessLog;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentAccessLogRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RestrictedAttachmentServiceTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '4', '\n', 0};

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID caseId = UUID.randomUUID();

    private RestrictedAttachmentRepository attachments;
    private RestrictedAttachmentAccessLogRepository accessLogs;
    private AssetRepository assets;
    private AuthorizationService auth;
    private AssetStorage storage;
    private RestrictedAttachmentService service;

    @BeforeEach
    void setUp() {
        attachments = mock(RestrictedAttachmentRepository.class);
        accessLogs = mock(RestrictedAttachmentAccessLogRepository.class);
        assets = mock(AssetRepository.class);
        BranchRepository branches = mock(BranchRepository.class);
        UserRepository users = mock(UserRepository.class);
        auth = mock(AuthorizationService.class);
        SecurityContextHelper security = mock(SecurityContextHelper.class);
        storage = mock(AssetStorage.class);
        VirusScanner scanner = mock(VirusScanner.class);
        PlanEntitlementService entitlements = mock(PlanEntitlementService.class);

        when(security.getAuthenticatedUser()).thenReturn(new AuthenticatedUser(actorId, orgId, "staff@school.test"));
        when(users.findByIdAndOrganizationId(actorId, orgId))
                .thenReturn(Optional.of(User.builder().id(actorId).isActive(true).isArchived(false).build()));
        when(branches.existsByIdAndOrganizationId(branchId, orgId)).thenReturn(true);
        when(entitlements.limit(orgId, PlanEntitlementService.STORAGE_LIMIT_MB)).thenReturn(Optional.empty());
        when(attachments.saveAndFlush(any())).thenAnswer(i -> {
            RestrictedAttachment row = i.getArgument(0);
            if (row.getId() == null) row.setId(UUID.randomUUID());
            return row;
        });

        service = new RestrictedAttachmentService(
                attachments, accessLogs, assets, branches, users, auth, security,
                storage, new AssetValidator(), scanner, entitlements);
        ReflectionTestUtils.setField(service, "maxFileBytes", 10L * 1024 * 1024);
        ReflectionTestUtils.setField(service, "maxTotalBytes", 1024L * 1024 * 1024);
    }

    @Test
    void assetViewPermissionCannotAccessRestrictedWelfareAttachments() {
        UUID attachmentId = UUID.randomUUID();
        when(auth.hasPermission(actorId, orgId, branchId, "ASSET_VIEW")).thenReturn(true);
        when(auth.hasPermission(actorId, orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_VIEW")).thenReturn(false);
        when(auth.hasPermission(actorId, orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_MANAGE")).thenReturn(false);
        when(attachments.findByIdAndOrganizationIdAndDeletedAtIsNull(attachmentId, orgId))
                .thenReturn(Optional.of(RestrictedAttachment.builder()
                        .id(attachmentId)
                        .organizationId(orgId)
                        .branchId(branchId)
                        .domain(RestrictedAttachmentDomain.HOSTEL_WELFARE)
                        .requiredPermission("HOSTEL_WELFARE_ATTACHMENT_VIEW")
                        .storageKey("restricted/" + orgId + "/hostel_welfare/file")
                        .originalFilename("case.pdf")
                        .contentType("application/pdf")
                        .sha256("abc")
                        .build()));

        assertThatThrownBy(() -> service.download(attachmentId, RestrictedAttachmentDomain.HOSTEL_WELFARE, branchId))
                .isInstanceOf(AccessDeniedException.class);
        verify(storage, never()).read(any());

        ArgumentCaptor<RestrictedAttachmentAccessLog> logCaptor =
                ArgumentCaptor.forClass(RestrictedAttachmentAccessLog.class);
        verify(accessLogs).saveAndFlush(logCaptor.capture());
        assertThat(logCaptor.getValue().getAction()).isEqualTo(RestrictedAttachmentAccessLog.Action.DENIED);
        assertThat(logCaptor.getValue().getOutcome()).isEqualTo(RestrictedAttachmentAccessLog.Outcome.DENIED);

        MockMultipartFile file = new MockMultipartFile("file", "note.pdf", "application/pdf", PDF);
        assertThatThrownBy(() -> service.upload(
                file, RestrictedAttachmentDomain.HOSTEL_WELFARE, "WELFARE_CASE", caseId, branchId, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void crossTenantDownloadReturnsNotFound() {
        UUID attachmentId = UUID.randomUUID();
        when(attachments.findByIdAndOrganizationIdAndDeletedAtIsNull(attachmentId, orgId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.download(attachmentId, RestrictedAttachmentDomain.TRANSPORT_STAFF_CREDENTIAL, branchId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void authorizedUploadStoresIsolatedKeyAndLogsAccess() {
        when(auth.hasPermission(actorId, orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_MANAGE")).thenReturn(true);
        MockMultipartFile file = new MockMultipartFile("file", "report.pdf", "application/pdf", PDF);

        var meta = service.upload(
                file, RestrictedAttachmentDomain.HOSTEL_WELFARE, "WELFARE_CASE", caseId, branchId, null);

        assertThat(meta.domain()).isEqualTo(RestrictedAttachmentDomain.HOSTEL_WELFARE);
        verify(storage).store(startsWith("restricted/" + orgId + "/hostel_welfare/"), eq(PDF));
        verify(assets, never()).saveAndFlush(any());
        verify(accessLogs).saveAndFlush(argThat(l ->
                l.getAction() == RestrictedAttachmentAccessLog.Action.UPLOAD
                        && l.getOutcome() == RestrictedAttachmentAccessLog.Outcome.ALLOWED));
    }
}
