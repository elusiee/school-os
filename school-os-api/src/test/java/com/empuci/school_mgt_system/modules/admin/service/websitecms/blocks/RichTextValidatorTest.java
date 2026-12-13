package com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class RichTextValidatorTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void acceptsValidRichTextDocument() throws Exception {
        JsonNode doc = mapper.readTree("""
                {
                  "format":"cms-richtext-v1",
                  "version":1,
                  "doc":[
                    {"type":"paragraph","children":[{"text":"Hello ","marks":[]},{"text":"world","marks":["bold","italic"]}]},
                    {"type":"heading","level":2,"children":[{"text":"Title","marks":[]}]},
                    {"type":"bullet_list","items":[{"type":"list_item","children":[{"text":"Item","marks":[]}]}]},
                    {"type":"ordered_list","items":[{"type":"list_item","children":[{"text":"One","marks":["underline"]}]}]},
                    {"type":"blockquote","children":[{"type":"paragraph","children":[{"text":"Quote","marks":["inline_code"]}]}]},
                    {"type":"paragraph","children":[{"type":"link","href":"https://example.com","children":[{"text":"Link","marks":[]}]}]}
                  ]
                }
                """);

        RichTextValidator.ValidationResult result = RichTextValidator.validate(doc);

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void rejectsUnknownNodeTypeAndMarks() throws Exception {
        JsonNode doc = mapper.readTree("""
                {
                  "format":"cms-richtext-v1",
                  "version":1,
                  "doc":[
                    {"type":"script","children":[{"text":"x","marks":["blink"]}]}
                  ]
                }
                """);

        RichTextValidator.ValidationResult result = RichTextValidator.validate(doc);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("not supported");
    }

    @Test
    void rejectsHeadingLevelOutsideH2ToH4() throws Exception {
        JsonNode doc = mapper.readTree("""
                {"format":"cms-richtext-v1","version":1,"doc":[{"type":"heading","level":1,"children":[{"text":"No","marks":[]}]}]}
                """);

        RichTextValidator.ValidationResult result = RichTextValidator.validate(doc);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("level");
    }

    @Test
    void rejectsUnsafeLinksAndUnknownFields() throws Exception {
        JsonNode doc = mapper.readTree("""
                {
                  "format":"cms-richtext-v1",
                  "version":1,
                  "doc":[
                    {"type":"paragraph","children":[{"type":"link","href":"javascript:alert(1)","children":[{"text":"x","marks":[]}],"onclick":"bad"}]}
                  ]
                }
                """);

        RichTextValidator.ValidationResult result = RichTextValidator.validate(doc);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("unsafe URL");
        assertThat(result.message()).contains("unsupported field");
    }

    @Test
    void rejectsRawHtmlMarkupInText() throws Exception {
        JsonNode doc = mapper.readTree("""
                {"format":"cms-richtext-v1","version":1,"doc":[{"type":"paragraph","children":[{"text":"<script>alert(1)</script>","marks":[]}]}]}
                """);

        RichTextValidator.ValidationResult result = RichTextValidator.validate(doc);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("disallowed markup");
    }
}
