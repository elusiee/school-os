package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.Id;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class CmsArticleEntityMappingTest {

    @Test
    void articleHasOptimisticLockRowVersion() throws Exception {
        Field f = CmsArticle.class.getDeclaredField("rowVersion");
        assertThat(f.isAnnotationPresent(Version.class)).isTrue();
        assertThat(f.getType()).isEqualTo(Long.class);
    }

    @Test
    void articleHasScheduleMaxAttemptsField() throws Exception {
        Field f = CmsArticle.class.getDeclaredField("scheduleMaxAttempts");
        assertThat(f.getType()).isEqualTo(Integer.class);
        jakarta.persistence.Column col = f.getAnnotation(jakarta.persistence.Column.class);
        assertThat(col.nullable()).isFalse();
    }

    @Test
    void articleVersionBlocksJsonIsMappedAsJsonb() throws Exception {
        Field f = CmsArticleVersion.class.getDeclaredField("blocksJson");
        JdbcTypeCode jdbcTypeCode = f.getAnnotation(JdbcTypeCode.class);
        assertThat(jdbcTypeCode).isNotNull();
        jakarta.persistence.Column col = f.getAnnotation(jakarta.persistence.Column.class);
        assertThat(col.columnDefinition()).isEqualTo("jsonb");
        assertThat(col.nullable()).isFalse();
    }

    @Test
    void scheduleAttemptHasRequiredHistoryFields() throws Exception {
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("scheduledVersionId").getType()).isEqualTo(java.util.UUID.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("retryGeneration").getType()).isEqualTo(Integer.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("attemptNo").getType()).isEqualTo(Integer.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("startedAt").getType()).isEqualTo(java.time.OffsetDateTime.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("completedAt").getType()).isEqualTo(java.time.OffsetDateTime.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("outcome").getType()).isEqualTo(String.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("scheduledAtSnapshot").getType()).isEqualTo(java.time.OffsetDateTime.class);
        assertThat(CmsArticleScheduleAttempt.class.getDeclaredField("createdAt").getType()).isEqualTo(java.time.OffsetDateTime.class);
    }

    @Test
    void slugRegistryUsesSlugAsPrimaryKey() throws Exception {
        Field slug = CmsArticleSlugRegistry.class.getDeclaredField("slug");
        assertThat(slug.isAnnotationPresent(Id.class)).isTrue();
        assertThat(CmsArticleSlugRegistry.class.getDeclaredField("publishedVersionId").getType()).isEqualTo(java.util.UUID.class);
        assertThat(CmsArticleSlugRegistry.class.getDeclaredField("scheduledVersionId").getType()).isEqualTo(java.util.UUID.class);
        assertThat(CmsArticleSlugRegistry.class.getDeclaredField("updatedAt").getType()).isEqualTo(java.time.OffsetDateTime.class);
    }
}
