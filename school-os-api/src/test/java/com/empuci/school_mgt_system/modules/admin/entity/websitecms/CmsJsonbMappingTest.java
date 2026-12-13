package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the JSONB mapping for CMS entities that store JSON documents as String.
 * Root cause: without @JdbcTypeCode(SqlTypes.JSON), Hibernate binds String as VARCHAR,
 * which PostgreSQL rejects for jsonb columns ("column is of type jsonb but expression is
 * of type character varying"). The field type remains String (JSON text) to avoid
 * double-encoding and to preserve the existing service contract.
 */
class CmsJsonbMappingTest {

    @Test
    void cmsPageVersion_blocksJson_isMappedAsJdbcJson() throws Exception {
        Field field = CmsPageVersion.class.getDeclaredField("blocksJson");
        JdbcTypeCode jdbcTypeCode = field.getAnnotation(JdbcTypeCode.class);

        assertThat(field.getType()).isEqualTo(String.class);
        assertThat(jdbcTypeCode).as("@JdbcTypeCode on blocksJson").isNotNull();
        assertThat(jdbcTypeCode.value()).isEqualTo(SqlTypes.JSON);
    }

    @Test
    void cmsSettings_valueJson_isMappedAsJdbcJson() throws Exception {
        Field field = CmsSettings.class.getDeclaredField("valueJson");
        JdbcTypeCode jdbcTypeCode = field.getAnnotation(JdbcTypeCode.class);

        assertThat(field.getType()).isEqualTo(String.class);
        assertThat(jdbcTypeCode).as("@JdbcTypeCode on valueJson").isNotNull();
        assertThat(jdbcTypeCode.value()).isEqualTo(SqlTypes.JSON);
    }

    @Test
    void cmsFooter_configJson_isMappedAsJdbcJson() throws Exception {
        Field field = CmsFooter.class.getDeclaredField("configJson");
        JdbcTypeCode jdbcTypeCode = field.getAnnotation(JdbcTypeCode.class);

        assertThat(field.getType()).isEqualTo(String.class);
        assertThat(jdbcTypeCode).as("@JdbcTypeCode on configJson").isNotNull();
        assertThat(jdbcTypeCode.value()).isEqualTo(SqlTypes.JSON);
    }

    @Test
    void cmsAuditLog_detailsJson_isMappedAsJdbcJson() throws Exception {
        Field field = CmsAuditLog.class.getDeclaredField("detailsJson");
        JdbcTypeCode jdbcTypeCode = field.getAnnotation(JdbcTypeCode.class);

        assertThat(field.getType()).isEqualTo(String.class);
        assertThat(jdbcTypeCode).as("@JdbcTypeCode on detailsJson").isNotNull();
        assertThat(jdbcTypeCode.value()).isEqualTo(SqlTypes.JSON);
    }
}
