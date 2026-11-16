package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.modules.legal.entity.LegalDocument;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.entity.LegalSetting;
import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentVersionRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalSettingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * On startup, adds the six starter documents (as DRAFTS, never published) and the empty legal settings, if
 * they are not there yet. Existing documents, versions and settings are never touched, so editing in the
 * platform is safe. Nothing goes live until platform staff review and publish it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LegalSeeder implements ApplicationRunner {

    private static final List<String> FILES = List.of(
            "terms-of-service.md", "privacy-policy.md", "data-processing-agreement.md",
            "refund-policy.md", "master-service-agreement.md", "cyber-liability-insurance-statement.md");

    private final LegalDocumentRepository documentRepository;
    private final LegalDocumentVersionRepository versionRepository;
    private final LegalSettingRepository settingRepository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            seedSettings();
            for (String file : FILES) {
                seedDocument(file);
            }
        } catch (Exception e) {
            // For example the legal migration has not been applied to this database yet.
            log.warn("Legal starter content was not seeded: {}", e.getMessage());
        }
    }

    private void seedSettings() throws IOException {
        for (String line : read("legal/settings.tsv").split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] parts = line.split("\t", 2);
            if (parts.length < 2 || settingRepository.existsById(parts[0].trim())) continue;
            LegalSetting s = new LegalSetting();
            s.setSettingKey(parts[0].trim());
            s.setDescription(parts[1].trim());
            settingRepository.save(s);                       // value stays null = "not set yet"
        }
    }

    private void seedDocument(String file) {
        try {
            Map<String, String> meta = new HashMap<>();
            String body = split(read("legal/" + file), meta);
            String key = meta.get("key");
            if (key == null || documentRepository.existsByDocKey(key)) return;

            LegalDocument d = new LegalDocument();
            d.setDocKey(key);
            d.setTitle(meta.getOrDefault("title", key));
            d.setCategory(meta.getOrDefault("category", "OTHER"));
            d.setAcceptanceScope(AcceptanceScope.valueOf(meta.getOrDefault("scope", "NONE")));
            d.setRequiresAcceptance(Boolean.parseBoolean(meta.getOrDefault("requiresAcceptance", "false")));
            d.setPublicDocument(Boolean.parseBoolean(meta.getOrDefault("public", "true")));
            d = documentRepository.save(d);

            LegalDocumentVersion v = new LegalDocumentVersion();
            v.setDocumentId(d.getId());
            v.setVersionLabel("1.0");
            v.setStatus(VersionStatus.DRAFT);
            v.setContent(body);
            v.setChangeSummary("Starter draft generated for this platform. It must be reviewed by a qualified lawyer "
                    + "and all legal settings filled in before it is published.");
            versionRepository.save(v);
            log.info("Legal starter draft added: {}", key);
        } catch (Exception e) {
            log.warn("Legal starter document {} not added: {}", file, e.getMessage());
        }
    }

    /** Splits the "---" header block (key: value lines) from the markdown body. */
    static String split(String raw, Map<String, String> meta) {
        String text = raw.replace("\r\n", "\n");
        if (!text.startsWith("---\n")) return text;
        int end = text.indexOf("\n---\n", 4);
        if (end < 0) return text;
        for (String line : text.substring(4, end).split("\n")) {
            int colon = line.indexOf(':');
            if (colon > 0) meta.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
        }
        return text.substring(end + 5).trim() + "\n";
    }

    private static String read(String path) throws IOException {
        return new String(new ClassPathResource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
