package com.empuci.school_mgt_system.modules.organization.dto.request;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BrandingConfigTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void unknownBrandingKeysAreToleratedAtRootAndNestedLevels() throws Exception {
        String json = """
                {
                  "theme": { "primaryColor": "#039C88", "futureThemeKey": "kept-by-frontend" },
                  "assets": { "logo": "/logos/school.png", "unknownAssetKey": 42 },
                  "layout": {
                    "sidebar": { "position": "left", "experimental": true },
                    "futureLayoutKey": { "nested": "value" }
                  },
                  "school": { "name": "Sunrise School", "newUiField": "future" },
                  "unknownRootKey": "also tolerated"
                }
                """;

        // Would throw UnrecognizedPropertyException when ignoreUnknown was false.
        BrandingConfig config = objectMapper.readValue(json, BrandingConfig.class);

        assertThat(config.theme().primaryColor()).isEqualTo("#039C88");
        assertThat(config.assets().logo()).isEqualTo("/logos/school.png");
        assertThat(config.layout().sidebar().position()).isEqualTo("left");
        assertThat(config.school().name()).isEqualTo("Sunrise School");
    }
}
