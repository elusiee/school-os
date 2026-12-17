package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomSection;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomValue;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcCustomSectionRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcCustomValueRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcRatingScaleRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcTemplateVersionRepository;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportCardCustomSectionAuthorizationTest {
    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();
    private static final UUID TERM_ID = UUID.randomUUID();

    @Mock private RcCustomSectionRepository sections;
    @Mock private RcCustomValueRepository values;
    @Mock private RcRatingScaleRepository scales;
    @Mock private RcTemplateVersionRepository templateVersions;
    @Mock private ReportCardDataEntryGuard entryGuard;
    @Mock private UserRepository users;
    @Mock private AuditService audit;
    @Mock private AuthorizationService authorization;
    @Mock private SecurityContextHelper security;

    private ReportCardCustomSectionService service;

    @BeforeEach
    void setUp() {
        service = new ReportCardCustomSectionService(
                sections, values, scales, templateVersions, entryGuard, users, audit,
                authorization, security);
    }

    @Test
    void termWideValueReadRequiresOrganizationWideViewPermission() {
        when(sections.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(ORGANIZATION_ID))
                .thenReturn(List.of());
        when(values.findByOrganizationIdAndTermId(ORGANIZATION_ID, TERM_ID)).thenReturn(List.of());

        service.valuesForTerm(ORGANIZATION_ID, TERM_ID);

        verify(entryGuard).requireOrganizationWidePermission(
                ORGANIZATION_ID, TERM_ID, "REPORT_CARD_TEMPLATE_VIEW", "RESULT_VIEW");
    }

    @Test
    void termWideValueReadFiltersStudentAndTermValuesByTheirOwnScopes() {
        UUID studentId = UUID.randomUUID();
        RcCustomValue studentValue = org.mockito.Mockito.mock(RcCustomValue.class);
        RcCustomValue termValue = org.mockito.Mockito.mock(RcCustomValue.class);
        when(studentValue.getStudentProfileId()).thenReturn(studentId);
        when(studentValue.getSectionId()).thenReturn(SECTION_ID);
        when(security.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(values.findByOrganizationIdAndTermId(ORGANIZATION_ID, TERM_ID))
                .thenReturn(List.of(studentValue, termValue));
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, null,
                "RESULT_VIEW", ResourceType.STUDENT, studentId)).thenReturn(true);
        when(authorization.hasOrganizationPermission(USER_ID, ORGANIZATION_ID, null, "RESULT_VIEW"))
                .thenReturn(false);

        List<RcDtos.CustomValue> visible = service.valuesForTerm(ORGANIZATION_ID, TERM_ID);

        org.junit.jupiter.api.Assertions.assertEquals(1, visible.size());
        org.junit.jupiter.api.Assertions.assertEquals(studentId, visible.getFirst().studentProfileId());
        verify(authorization).hasResourceAccess(USER_ID, ORGANIZATION_ID, null,
                "RESULT_VIEW", ResourceType.STUDENT, studentId);
        verify(authorization).hasOrganizationPermission(USER_ID, ORGANIZATION_ID, null, "RESULT_VIEW");
    }

    @Test
    void termWideValueWriteRejectsAppointmentOnlyDataEntry() {
        RcCustomSection section = RcCustomSection.builder()
                .id(SECTION_ID)
                .organizationId(ORGANIZATION_ID)
                .name("Term note")
                .scopeType("TERM")
                .fields(List.of(Map.of("key", "note", "label", "Note", "type", "SHORT_TEXT", "required", false)))
                .build();
        when(sections.findByIdAndOrganizationId(SECTION_ID, ORGANIZATION_ID)).thenReturn(Optional.of(section));
        doThrow(new AccessDeniedException("Organization-wide permission required"))
                .when(entryGuard).requireOrganizationWidePermission(
                        ORGANIZATION_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY");

        assertThrows(AccessDeniedException.class, () -> service.saveValue(
                ORGANIZATION_ID, USER_ID, SECTION_ID,
                new RcDtos.CustomValueRequest("TERM", TERM_ID, null, Map.of("note", "School-wide note"))));

        verify(values, never()).save(any());
    }
}
