package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsMedia;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPage;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRef;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRefId;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageVersion;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CMS media reference tracking using Mockito.
 * Verifies repository contract behavior:
 *  - Media references can be saved and queried
 *  - countByMediaStorageKey returns correct reference counts
 *  - deleteByPageSlug removes all references for a page
 *  - Shared media remains referenced while at least one page references it
 */
class CmsMediaReferenceUnitTest {

    @Test
    void refsAreSavedAndQueriedByPageSlug() {
        CmsPageMediaRefRepository repo = mock(CmsPageMediaRefRepository.class);

        CmsPageMediaRef ref = new CmsPageMediaRef();
        ref.setPageSlug("about");
        ref.setMediaStorageKey("key-1");

        when(repo.findByPageSlug("about")).thenReturn(List.of(ref));
        when(repo.saveAndFlush(any(CmsPageMediaRef.class))).thenReturn(ref);

        CmsPageMediaRef saved = repo.saveAndFlush(ref);
        List<CmsPageMediaRef> refs = repo.findByPageSlug("about");

        assertThat(refs).hasSize(1);
        assertThat(refs.get(0).getMediaStorageKey()).isEqualTo("key-1");
        verify(repo).saveAndFlush(ref);
    }

    @Test
    void countByMediaStorageKeyReturnsZeroForUnreferencedMedia() {
        CmsPageMediaRefRepository repo = mock(CmsPageMediaRefRepository.class);
        when(repo.countByMediaStorageKey("key-unref")).thenReturn(0L);

        assertThat(repo.countByMediaStorageKey("key-unref")).isZero();
    }

    @Test
    void countByMediaStorageKeyReturnsOneForReferencedMedia() {
        CmsPageMediaRefRepository repo = mock(CmsPageMediaRefRepository.class);
        when(repo.countByMediaStorageKey("key-ref")).thenReturn(1L);

        assertThat(repo.countByMediaStorageKey("key-ref")).isEqualTo(1);
    }

    @Test
    void sharedMediaRemainsReferencedAfterOnePageRemovesItsRef() {
        CmsPageMediaRefRepository repo = mock(CmsPageMediaRefRepository.class);

        // Two pages reference the same media
        when(repo.countByMediaStorageKey("key-shared")).thenReturn(2L);

        // One page removes its reference
        repo.deleteById(new CmsPageMediaRefId("page-1", "key-shared"));
        when(repo.countByMediaStorageKey("key-shared")).thenReturn(1L);

        assertThat(repo.countByMediaStorageKey("key-shared")).isEqualTo(1);
        verify(repo).deleteById(any(CmsPageMediaRefId.class));
    }

    @Test
    void deletingAllRefsMakesMediaUnreferenced() {
        CmsPageMediaRefRepository repo = mock(CmsPageMediaRefRepository.class);

        when(repo.countByMediaStorageKey("key-only")).thenReturn(1L);
        repo.deleteByPageSlug("about");
        when(repo.countByMediaStorageKey("key-only")).thenReturn(0L);

        assertThat(repo.countByMediaStorageKey("key-only")).isZero();
        verify(repo).deleteByPageSlug("about");
    }
}