package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsAuditLogDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsAuditLog;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsAuditLogRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmsAuditServiceTest {

    private final CmsAuditLogRepository repository = mock(CmsAuditLogRepository.class);
    private final CmsAuditService service = new CmsAuditService(repository);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            "admin@school.test"
    );

    @Test
    void logPersistsAuditEntry() throws Exception {
        when(repository.saveAndFlush(any(CmsAuditLog.class))).thenAnswer(inv -> {
            CmsAuditLog a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            a.setCreatedAt(OffsetDateTime.now());
            return a;
        });

        service.log(principal, "CMS_PAGE_CREATE", "cms_page", "about",
                Map.of("slug", "about", "title", "About"));

        var captor = org.mockito.ArgumentCaptor.forClass(CmsAuditLog.class);
        verify(repository).saveAndFlush(captor.capture());
        CmsAuditLog saved = captor.getValue();

        assertThat(saved.getAdminId()).isEqualTo(principal.adminId());
        assertThat(saved.getAdminEmail()).isEqualTo("admin@school.test");
        assertThat(saved.getAction()).isEqualTo("CMS_PAGE_CREATE");
        assertThat(saved.getEntityType()).isEqualTo("cms_page");
        assertThat(saved.getEntityId()).isEqualTo("about");

        // details_json must be a raw JSON object (not a quoted JSON string)
        assertThat(saved.getDetailsJson()).startsWith("{");
        assertThat(saved.getDetailsJson()).doesNotStartWith("\"{");

        JsonNode details = JsonMapper.builder().build().readTree(saved.getDetailsJson());
        assertThat(details.isObject()).isTrue();
        assertThat(details.get("slug").asString()).isEqualTo("about");
        assertThat(details.get("title").asString()).isEqualTo("About");
    }

    @Test
    void logWithNullDetails_persistsEmptyJsonObject() throws Exception {
        when(repository.saveAndFlush(any(CmsAuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        service.log(principal, "CMS_PAGE_PUBLISH", "cms_page", "about", null);

        var captor = org.mockito.ArgumentCaptor.forClass(CmsAuditLog.class);
        verify(repository).saveAndFlush(captor.capture());
        String detailsJson = captor.getValue().getDetailsJson();

        assertThat(detailsJson).isEqualTo("{}");
        JsonNode details = JsonMapper.builder().build().readTree(detailsJson);
        assertThat(details.isObject()).isTrue();
        assertThat(details.isEmpty()).isTrue();
    }

    @Test
    void listAuditLogLimitsResults() {
        CmsAuditLog a1 = new CmsAuditLog();
        a1.setId(UUID.randomUUID());
        a1.setAction("CMS_PAGE_CREATE");
        a1.setCreatedAt(OffsetDateTime.now());

        CmsAuditLog a2 = new CmsAuditLog();
        a2.setId(UUID.randomUUID());
        a2.setAction("CMS_PAGE_EDIT");
        a2.setCreatedAt(OffsetDateTime.now());

        when(repository.findByOrderByCreatedAtDesc()).thenReturn(List.of(a1, a2));

        List<CmsAuditLogDto> dtos = service.listAuditLog(principal, 1);

        assertThat(dtos).hasSize(1);
        assertThat(dtos.get(0).action()).isEqualTo("CMS_PAGE_CREATE");
    }
}