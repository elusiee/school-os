package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsSettingsDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsSettings;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsSettingsRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsSettingsService {

    private final CmsSettingsRepository settingsRepository;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsSettingsDto> listSettings(AdminAuthenticatedUser principal) {
        return settingsRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsSettingsDto> listPublicSettings() {
        return settingsRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsSettingsDto getSetting(String key, AdminAuthenticatedUser principal) {
        CmsSettings s = settingsRepository.findById(key)
                .orElseThrow(() -> new ResourceNotFoundException("Setting not found: " + key));
        return toDto(s);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public Object getSettingValue(String key) {
        CmsSettings s = settingsRepository.findById(key)
                .orElseThrow(() -> new ResourceNotFoundException("Setting not found: " + key));
        return readValue(s.getValueJson());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsSettingsDto upsertSetting(String key, Object value, AdminAuthenticatedUser principal) {
        CmsSettings s = settingsRepository.findById(key).orElse(null);
        if (s == null) {
            s = new CmsSettings();
            s.setKey(key);
        }
        s.setValueJson(writeValue(value));
        s.setUpdatedBy(principal.adminId());
        s.setUpdatedAt(OffsetDateTime.now());
        CmsSettings saved = settingsRepository.saveAndFlush(s);
        log.info("Setting {} updated by {}", key, principal.email());
        return toDto(saved);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteSetting(String key, AdminAuthenticatedUser principal) {
        if (!settingsRepository.existsById(key)) {
            throw new ResourceNotFoundException("Setting not found: " + key);
        }
        settingsRepository.deleteById(key);
        log.info("Setting {} deleted by {}", key, principal.email());
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    private CmsSettingsDto toDto(CmsSettings s) {
        return new CmsSettingsDto(
                s.getKey(),
                readValue(s.getValueJson()),
                s.getUpdatedAt() != null ? s.getUpdatedAt().toString() : null,
                s.getUpdatedBy()
        );
    }

    @SuppressWarnings("unchecked")
    private Object readValue(String json) {
        try {
            JsonNode node = objectMapper.readTree(json == null || json.isBlank() ? "{}" : json);
            if (node.isObject()) {
                return objectMapper.treeToValue(node, Map.class);
            }
            if (node.isArray()) {
                return objectMapper.treeToValue(node, List.class);
            }
            return node.asText();
        } catch (Exception e) {
            return json;
        }
    }

    private String writeValue(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid setting value: " + e.getMessage());
        }
    }
}
