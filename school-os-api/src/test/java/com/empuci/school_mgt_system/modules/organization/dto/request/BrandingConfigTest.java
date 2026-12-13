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

    @Test
    void preloaderOverrideSerializesAndValidatesModeAndVariant() throws Exception {
        String json = """
                {
                  "preloader": {
                    "mode": "CUSTOM",
                    "name": "Sunrise Academy",
                    "tagline": "Opening portal...",
                    "variant": "PULSE",
                    "accentColor": "#1e3a8a",
                    "showSchoolLogo": true,
                    "showProgressBar": true,
                    "transitionOnRouteChange": false
                  }
                }
                """;

        BrandingConfig config = objectMapper.readValue(json, BrandingConfig.class);

        assertThat(config.preloader()).isNotNull();
        assertThat(config.preloader().mode()).isEqualTo("CUSTOM");
        assertThat(config.preloader().name()).isEqualTo("Sunrise Academy");
        assertThat(config.preloader().variant()).isEqualTo("PULSE");
        assertThat(config.preloader().showSchoolLogo()).isTrue();
        assertThat(config.preloader().transitionOnRouteChange()).isFalse();
    }
}
