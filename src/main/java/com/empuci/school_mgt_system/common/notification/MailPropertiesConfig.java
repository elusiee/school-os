package com.empuci.school_mgt_system.common.notification;

import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("migrate")
public class MailPropertiesConfig {

    @Bean
    public MailProperties mailProperties() {
        // Empty instance. No host set, so no JavaMailSender is created.
        // This exists only to satisfy MailConfigurationDiagnostic in the migrate profile.
        return new MailProperties();
    }
}