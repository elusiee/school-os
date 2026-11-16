package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.OrganizationNotificationSettingRequest;
import com.empuci.school_mgt_system.common.notification.model.OrganizationNotificationSetting;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.SecretCipher;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TenantNotificationSettingsService {

    private final OrganizationNotificationSettingRepository repository;
    private final SecretCipher secretCipher;

    public TenantNotificationSettingsService(OrganizationNotificationSettingRepository repository, SecretCipher secretCipher) {
        this.repository = repository;
        this.secretCipher = secretCipher;
    }

    public Map<String, String> getSettingsForGroup(String group) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new AnnouncementDeliveryException("Execution thread context missing an active tenant scope.");
        }

        Map<String, String> rawSettings = repository.findByOrganizationIdAndSettingGroup(organizationId, group.toUpperCase())
                .stream()
                .collect(Collectors.toMap(
                        OrganizationNotificationSetting::getSettingKey,
                        OrganizationNotificationSetting::getSettingValue
                ));

        if (rawSettings.isEmpty()) {
            throw new AnnouncementDeliveryException("Notification configuration details are missing for this tenant. Gateway cannot be initialized.");
        }

        return rawSettings.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> isSensitiveKey(entry.getKey()) ? secretCipher.decrypt(entry.getValue()) : entry.getValue()
                ));
    }

    @Transactional
    public void saveSettings(OrganizationNotificationSettingRequest request) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new AnnouncementDeliveryException("Execution thread context missing an active tenant scope.");
        }

        String group = request.getSettingGroup().toUpperCase();

        request.getConfigurations().forEach((key, value) -> {
            String processedValue = isSensitiveKey(key) ? secretCipher.encrypt(value) : value;

            Optional<OrganizationNotificationSetting> existingSetting =
                    repository.findByOrganizationIdAndSettingGroupAndSettingKey(organizationId, group, key);

            if (existingSetting.isPresent()) {
                OrganizationNotificationSetting setting = existingSetting.get();
                setting.setSettingValue(processedValue);
                repository.save(setting);
            } else {
                OrganizationNotificationSetting newSetting = OrganizationNotificationSetting.builder()
                        .organizationId(organizationId)
                        .settingGroup(group)
                        .settingKey(key)
                        .settingValue(processedValue)
                        .build();
                repository.save(newSetting);
            }
        });
    }

    public JavaMailSender getDynamicMailSender() {
        Map<String, String> mailConfig = getSettingsForGroup("EMAIL");

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(mailConfig.get("SMTP_HOST"));

        try {
            mailSender.setPort(Integer.parseInt(mailConfig.get("SMTP_PORT")));
        } catch (NumberFormatException e) {
            throw new AnnouncementDeliveryException("Invalid SMTP port configuration provided.");
        }

        mailSender.setUsername(mailConfig.get("SMTP_USERNAME"));
        mailSender.setPassword(mailConfig.get("SMTP_PASSWORD"));

        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "5000");

        // Dynamically configures connection security based on the tenant's chosen strategy
        String encryptionStrategy = mailConfig.getOrDefault("SMTP_ENCRYPTION_STRATEGY", "STARTTLS").toUpperCase();
        switch (encryptionStrategy) {
            case "SSL":
                props.put("mail.smtp.auth", "true");
                props.put("mail.smtp.socketFactory.port", mailConfig.get("SMTP_PORT"));
                props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
                props.put("mail.smtp.socketFactory.fallback", "false");
                break;
            case "STARTTLS":
            case "TLS":
                props.put("mail.smtp.auth", "true");
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.starttls.required", "true");
                break;
            default: // Plain text fallback (not recommended but preserves unsecured connections if needed)
                props.put("mail.smtp.auth", "false");
                props.put("mail.smtp.starttls.enable", "false");
                break;
        }

        return mailSender;
    }

    public void testSmtpConnection() {
        JavaMailSenderImpl sender = (JavaMailSenderImpl) getDynamicMailSender();
        try {
            sender.testConnection();
        } catch (Exception e) {
            throw new AnnouncementDeliveryException("Failed to establish diagnostic bridge connection with school SMTP gateway: " + e.getMessage());
        }
    }

    private boolean isSensitiveKey(String key) {
        String lowerKey = key.toLowerCase();
        return lowerKey.contains("password") || lowerKey.contains("secret") || lowerKey.contains("token") || lowerKey.contains("key");
    }
}
