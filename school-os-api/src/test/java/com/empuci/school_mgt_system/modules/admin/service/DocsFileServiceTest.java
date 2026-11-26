package com.empuci.school_mgt_system.modules.admin.service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DocsFileServiceTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String PARAGRAPH = "[{\"type\":\"paragraph\",\"text\":\"Hello **world**\"}]";

    @TempDir
    Path contentDir;

    @TempDir
    Path outside;

    private PlatformAuditLogService audit;
    private DocsFileService service;
    private final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        audit = mock(PlatformAuditLogService.class);
        service = new DocsFileService(audit, contentDir.toString());
    }

    private static JsonNode article(String slug, String group, int order, String blocks) {
        String json = """
                {"slug":"%s","title":"Title %s","group":"%s","order":%d,
                 "summary":"Summary","evidence":"Evidence","tags":["tag"],"blocks":%s}
                """.formatted(slug, slug, group, order, blocks);
        return MAPPER.readTree(json);
    }

    private static ResponseStatusException badRequest(Runnable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action::run);
        assertThat(ex.getStatusCode().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        return ex;
    }

    private static boolean createLink(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
            return true;
        } catch (IOException | UnsupportedOperationException ex) {
            return false; // Windows hosts without developer mode cannot create symlinks
        }
    }

    @Test
    void rejectsInvalidSlugGroupHtmlAndUnsafeUrls() {
        badRequest(() -> service.putArticle("Bad Slug!",
                article("Bad Slug!", "start", 1, PARAGRAPH), adminId));
        badRequest(() -> service.putArticle("a/b",
                article("a/b", "start", 1, PARAGRAPH), adminId));
        badRequest(() -> service.putArticle("welcome",
                article("other", "start", 1, PARAGRAPH), adminId));
        badRequest(() -> service.putArticle("welcome",
                article("welcome", "bogus", 1, PARAGRAPH), adminId));

        badRequest(() -> service.putArticle("welcome",
                article("welcome", "start", 1,
                        "[{\"type\":\"paragraph\",\"text\":\"<script>alert(1)</script>\"}]"), adminId));
        badRequest(() -> service.putArticle("welcome",
                article("welcome", "start", 1,
                        "[{\"type\":\"paragraph\",\"text\":\"[go](javascript:alert(1))\"}]"), adminId));
        badRequest(() -> service.putArticle("welcome",
                article("welcome", "start", 1,
                        "[{\"type\":\"figure\",\"src\":\"data:text/html,x\",\"alt\":\"a\",\"caption\":\"c\"}]"), adminId));

        assertThat(badRequest(() -> service.putArticle("welcome",
                ((ObjectNode) article("welcome", "start", 1, PARAGRAPH)).put("unexpected", "x"), adminId))
                .getReason()).contains("unknown property");
        assertThat(badRequest(() -> service.putArticle("welcome",
                article("welcome", "start", 1,
                        "[{\"type\":\"heading\",\"level\":3,\"text\":\"Hi\",\"bad\":1}]"), adminId))
                .getReason()).contains("unknown property");
    }

    @Test
    void putWritesArticleAndRegeneratesSortedManifest() throws IOException {
        service.putArticle("welcome", article("welcome", "start", 2, PARAGRAPH), adminId);
        service.putArticle("roles", article("roles", "access", 1, PARAGRAPH), adminId);

        assertThat(contentDir.resolve("welcome.json")).exists();
        assertThat(contentDir.resolve("roles.json")).exists();
        JsonNode stored = MAPPER.readTree(contentDir.resolve("welcome.json").toFile());
        assertThat(stored.path("title").asText()).isEqualTo("Title welcome");

        JsonNode manifest = MAPPER.readTree(contentDir.resolve("manifest.json").toFile());
        assertThat(manifest.isArray()).isTrue();
        assertThat(manifest.size()).isEqualTo(2);
        // Group order wins over the numeric order field.
        assertThat(manifest.get(0).path("slug").asText()).isEqualTo("welcome");
        assertThat(manifest.get(1).path("slug").asText()).isEqualTo("roles");
        assertThat(manifest.get(0).propertyNames()).containsExactlyInAnyOrder(
                "slug", "title", "group", "order", "summary", "evidence", "tags");
        assertThat(manifest.get(0).get("blocks")).isNull();

        verify(audit, atLeastOnce()).record(any(), any(), any(), eq("DOCS_FILE_SAVED"),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void getAndListReadFilesButSkipManifestAndDataDirectory() throws IOException {
        service.putArticle("welcome", article("welcome", "start", 1, PARAGRAPH), adminId);
        Path data = Files.createDirectory(contentDir.resolve("data"));
        Files.writeString(data.resolve("extra.json"), "{\"slug\":\"extra\"}");

        List<JsonNode> articles = service.listArticles();
        assertThat(articles).hasSize(1);
        assertThat(articles.get(0).path("slug").asText()).isEqualTo("welcome");
        assertThat(service.getArticle("welcome").path("title").asText()).isEqualTo("Title welcome");

        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> service.getArticle("missing"));
        assertThat(missing.getStatusCode().value()).isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Test
    void deleteRemovesFileUpdatesManifestAndAudits() throws IOException {
        service.putArticle("welcome", article("welcome", "start", 1, PARAGRAPH), adminId);
        service.deleteArticle("welcome", adminId);

        assertThat(contentDir.resolve("welcome.json")).doesNotExist();
        assertThat(MAPPER.readTree(contentDir.resolve("manifest.json").toFile()).isEmpty()).isTrue();
        verify(audit, atLeastOnce()).record(any(), any(), any(), eq("DOCS_FILE_DELETED"),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsSymlinkedArticleFileAndSymlinkedContentDirectory() throws IOException {
        Path link = contentDir.resolve("alias.json");
        if (!createLink(link, outside.resolve("secret.json"))) return; // symlinks unavailable on this host
        badRequest(() -> service.putArticle("alias",
                article("alias", "start", 1, PARAGRAPH), adminId));

        Path dirLink = outside.resolve("docs-link");
        assumeTrue(createLink(dirLink, contentDir), "symlinks unavailable on this host");
        DocsFileService linked = new DocsFileService(audit, dirLink.toString());
        assertThrows(IllegalStateException.class, linked::listArticles);
    }

    @Test
    void serviceKeepsArticleContentOutOfTheDatabase() {
        for (Field field : DocsFileService.class.getDeclaredFields()) {
            assertThat(field.getType().getName())
                    .doesNotContain("Repository")
                    .doesNotContain("EntityManager")
                    .doesNotContain("PlatformSetting");
        }
        Class<?>[] params = DocsFileService.class.getDeclaredConstructors()[0].getParameterTypes();
        assertThat(params).containsExactly(PlatformAuditLogService.class, String.class);
    }
}
