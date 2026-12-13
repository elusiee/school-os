package com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class CmsBlockValidatorTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void acceptsLegacyV1Blocks() throws Exception {
        var blocks = mapper.readTree("""
                [
                  {"type":"hero","heading":"H","subheading":"S","ctaLabel":"Go","ctaUrl":"/contact"},
                  {"type":"text","content":"Hello"},
                  {"type":"heading","text":"Title"},
                  {"type":"features","items":[{"title":"A","description":"B","actionLabel":"L","actionUrl":"/x"}]},
                  {"type":"cta","heading":"C","text":"T","primaryLabel":"P","primaryUrl":"/p","secondaryLabel":"S","secondaryUrl":"/s"},
                  {"type":"image","src":"/api/v1/public/website/media/k","alt":"a","caption":"c"}
                ]
                """);

        var result = CmsBlockValidator.validate(blocks);

        assertThat(result.valid()).isTrue();
    }

    @Test
    void acceptsRichTextBlockWithValidContent() throws Exception {
        var blocks = mapper.readTree("""
                [
                  {"type":"rich_text","content":{"format":"cms-richtext-v1","version":1,"doc":[{"type":"paragraph","children":[{"text":"Hi","marks":["bold"]}]}]}}
                ]
                """);

        var result = CmsBlockValidator.validate(blocks);

        assertThat(result.valid()).isTrue();
    }

    @Test
    void rejectsRichTextBlockWithUnsafeContent() throws Exception {
        var blocks = mapper.readTree("""
                [
                  {"type":"rich_text","content":{"format":"cms-richtext-v1","version":1,"doc":[{"type":"paragraph","children":[{"type":"link","href":"javascript:alert(1)","children":[{"text":"x","marks":[]}]}]}]}}
                ]
                """);

        var result = CmsBlockValidator.validate(blocks);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("unsafe URL");
    }

    @Test
    void rejectsUnknownBlockType() throws Exception {
        var blocks = mapper.readTree("""
                [{"type":"script","code":"alert(1)"}]
                """);

        var result = CmsBlockValidator.validate(blocks);

        assertThat(result.valid()).isFalse();
        assertThat(result.message()).contains("not supported");
    }
}
