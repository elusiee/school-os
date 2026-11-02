package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.PublishRequest;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.UpdateVersionRequest;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.entity.LegalSetting;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentVersionRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LegalDocumentServiceTest {

    private final UUID adminId = UUID.randomUUID();
    private final UUID docId = UUID.randomUUID();

    private LegalDocumentVersionRepository versions;
    private LegalSettingRepository settings;
    private LegalDocumentService service;

    @BeforeEach
    void setUp() {
        versions = mock(LegalDocumentVersionRepository.class);
        settings = mock(LegalSettingRepository.class);
        service = new LegalDocumentService(mock(LegalDocumentRepository.class), versions, settings);
        when(versions.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(versions.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private LegalDocumentVersion draft(String content) {
        LegalDocumentVersion v = new LegalDocumentVersion();
        v.setId(UUID.randomUUID());
        v.setDocumentId(docId);
        v.setVersionLabel("1.0");
        v.setStatus(VersionStatus.DRAFT);
        v.setContent(content);
        when(versions.findById(v.getId())).thenReturn(Optional.of(v));
        return v;
    }

    private LegalSetting setting(String key, String value) {
        LegalSetting s = new LegalSetting();
        s.setSettingKey(key);
        s.setSettingValue(value);
        return s;
    }

    @Test
    void publishIsRefusedWhileAnyPlaceholderIsUnsetAndNothingChanges() {
        LegalDocumentVersion v = draft("Owned by {{company_name}}, insured by {{insurer_name}}. Effective {{effective_date}}.");
        when(settings.findAll()).thenReturn(List.of(setting("company_name", "Acme Ltd"), setting("insurer_name", null)));

        ConflictException e = assertThrows(ConflictException.class, () -> service.publish(adminId, v.getId(), null));

        assertTrue(e.getMessage().contains("insurer_name"));
        assertEquals(VersionStatus.DRAFT, v.getStatus());
        assertNull(v.getRenderedContent());
        verify(versions, never()).saveAndFlush(any());
    }

    @Test
    void publishFreezesTheRenderedTextItsHashAndRetiresTheOldVersion() {
        LegalDocumentVersion v = draft("Owned by {{company_name}}. Effective {{effective_date}}.");
        when(settings.findAll()).thenReturn(List.of(setting("company_name", "Acme Ltd")));
        LegalDocumentVersion old = new LegalDocumentVersion();
        old.setId(UUID.randomUUID());
        old.setDocumentId(docId);
        old.setStatus(VersionStatus.PUBLISHED);
        when(versions.findByDocumentIdAndStatus(docId, VersionStatus.PUBLISHED)).thenReturn(Optional.of(old));

        service.publish(adminId, v.getId(), new PublishRequest(LocalDate.of(2026, 1, 5)));

        assertEquals(VersionStatus.PUBLISHED, v.getStatus());
        assertEquals("Owned by Acme Ltd. Effective 5 January 2026.", v.getRenderedContent());
        assertEquals(PlaceholderRenderer.sha256(v.getRenderedContent()), v.getContentHash());
        assertEquals(LocalDate.of(2026, 1, 5), v.getEffectiveDate());
        assertEquals(adminId, v.getPublishedBy());
        assertEquals(VersionStatus.RETIRED, old.getStatus());
    }

    @Test
    void aPublishedVersionCannotBePublishedOrEditedAgain() {
        LegalDocumentVersion v = draft("text");
        v.setStatus(VersionStatus.PUBLISHED);

        assertThrows(ConflictException.class, () -> service.publish(adminId, v.getId(), null));
        assertThrows(ConflictException.class, () -> service.updateDraft(v.getId(), new UpdateVersionRequest(null, "changed", null)));
        assertEquals("text", v.getContent());
    }

    @Test
    void previewListsWhatIsStillMissing() {
        LegalDocumentVersion v = draft("{{a}} {{b}}");
        when(settings.findAll()).thenReturn(List.of(setting("a", "1")));

        var preview = service.preview(v.getId());

        assertEquals(List.of("b"), preview.unresolvedPlaceholders());
    }
}
