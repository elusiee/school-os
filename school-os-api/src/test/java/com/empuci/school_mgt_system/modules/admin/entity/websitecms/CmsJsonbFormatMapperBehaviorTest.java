package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import org.hibernate.type.descriptor.java.StringJavaType;
import org.hibernate.type.format.jackson.Jackson3JsonFormatMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the actual Hibernate JSON FormatMapper behavior used by this project
 * (Hibernate 7 / Jackson 3 via Jackson3JsonFormatMapper) for String-typed JSON attributes.
 *
 * This matters because @JdbcTypeCode(SqlTypes.JSON) on a String field could either:
 *  - pass raw JSON text through (safe for our String-contains-JSON contract), OR
 *  - JSON-encode the String as a scalar (double-encoding: "[...]" becomes a quoted string).
 *
 * These tests use the real Jackson3JsonFormatMapper + StringJavaType (the Hibernate JavaType
 * for String fields), not mocks.
 */
class CmsJsonbFormatMapperBehaviorTest {

    private final Jackson3JsonFormatMapper formatMapper = new Jackson3JsonFormatMapper();

    @Test
    void stringJsonArray_roundTripsAsRawJson_notDoubleEncoded() {
        String rawJsonArray = "[{\"type\":\"hero\",\"heading\":\"About School OS\",\"subheading\":\"Welcome\"}]";

        // Write path (Java attribute -> DB JSON): Hibernate calls toString(value, javaType, options)
        String dbJson = formatMapper.toString(rawJsonArray, StringJavaType.INSTANCE, null);

        // Must be the raw JSON array, NOT a quoted/escaped JSON string scalar.
        assertThat(dbJson).isEqualTo(rawJsonArray);
        assertThat(dbJson).startsWith("[");
        assertThat(dbJson).doesNotStartWith("\"[");
        assertThat(dbJson).doesNotContain("\\\""); // would indicate double-encoding

        // Read path (DB JSON -> Java attribute): Hibernate calls fromString(charSeq, javaType, options)
        Object readBack = formatMapper.fromString(dbJson, StringJavaType.INSTANCE, null);

        assertThat(readBack).isInstanceOf(String.class);
        assertThat((String) readBack).isEqualTo(rawJsonArray);
        assertThat((String) readBack).startsWith("[");
    }

    @Test
    void stringJsonObject_roundTripsAsRawJson_notDoubleEncoded() {
        String rawJsonObject = "{\"siteName\":\"School OS\",\"contactEmail\":\"info@example.com\"}";

        String dbJson = formatMapper.toString(rawJsonObject, StringJavaType.INSTANCE, null);

        assertThat(dbJson).isEqualTo(rawJsonObject);
        assertThat(dbJson).startsWith("{");
        assertThat(dbJson).doesNotStartWith("\"{");

        Object readBack = formatMapper.fromString(dbJson, StringJavaType.INSTANCE, null);
        assertThat(readBack).isInstanceOf(String.class);
        assertThat((String) readBack).isEqualTo(rawJsonObject);
    }

    @Test
    void confirmsJackson3FormatMapperIsAvailable() {
        // Sanity: this project runs on Jackson 3 (tools.jackson) / Hibernate 7; the Jackson 3
        // FormatMapper must be present. Spring Boot 4 auto-configures the Jackson 3 JSON format
        // mapper when Jackson 3 is on the classpath.
        assertThat(formatMapper).isInstanceOf(Jackson3JsonFormatMapper.class);
        assertThat(org.hibernate.Version.getVersionString()).startsWith("7.");
    }
}
