package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardBranchSignatoryRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardUserSignatureRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportCardSignatoryOrganizationScopeTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();

    @Mock private ReportCardBranchSignatoryRepository branchSignatories;
    @Mock private ReportCardUserSignatureRepository userSignatures;
    @Mock private BranchRepository branches;
    @Mock private UserRepository users;
    @Mock private ClassSectionRepository sections;
    @Mock private AssetRepository assets;
    @Mock private OrganizationBrandingRepository branding;
    @Mock private TermResultRepository termResults;
    @Mock private AssetService assetService;
    @Mock private AuthorizationService authorization;
    @Mock private SecurityContextHelper security;
    @Mock private AuditService audit;

    @AfterEach
    void clearBranchContext() {
        BranchContext.clear();
    }

    @Test
    void branchScopedSettingsGrantCannotChangeOrganizationSchoolStamp() {
        BranchContext.setBranchId(BRANCH_ID);
        when(security.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(USER_ID, ORGANIZATION_ID, "staff@school.test"));
        when(authorization.hasOrganizationPermission(
                USER_ID, ORGANIZATION_ID, null, "SCHOOL_SETTINGS_UPDATE")).thenReturn(false);
        ReportCardSignatoryService service = service();

        assertThrows(AccessDeniedException.class, () -> service.updateSchoolStamp(null));
        assertThrows(AccessDeniedException.class,
                () -> service.uploadSchoolStamp(new MockMultipartFile("file", "stamp.png", "image/png", new byte[]{1})));

        verify(branding, never()).save(any(OrganizationBranding.class));
        verify(assetService, never()).uploadReportCardImage(any(), any());
    }

    @Test
    void organizationScopedSettingsGrantCanChangeSchoolStamp() {
        AuthenticatedUser owner = new AuthenticatedUser(USER_ID, ORGANIZATION_ID, "owner@school.test");
        when(security.getAuthenticatedUser()).thenReturn(owner);
        when(authorization.hasOrganizationPermission(
                USER_ID, ORGANIZATION_ID, null, "SCHOOL_SETTINGS_UPDATE")).thenReturn(true);
        when(branding.findById(ORGANIZATION_ID)).thenReturn(Optional.empty());
        when(branding.save(any(OrganizationBranding.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(users.findByOrganizationIdAndId(ORGANIZATION_ID, USER_ID))
                .thenReturn(Optional.of(User.builder().id(USER_ID).build()));

        ReportCardSignatoryService service = service();

        service.updateSchoolStamp(null);

        verify(branding).save(any(OrganizationBranding.class));
    }

    private ReportCardSignatoryService service() {
        return new ReportCardSignatoryService(
                branchSignatories, userSignatures, branches, users, sections,
                assets, branding, termResults, assetService, authorization, security, audit);
    }
}
