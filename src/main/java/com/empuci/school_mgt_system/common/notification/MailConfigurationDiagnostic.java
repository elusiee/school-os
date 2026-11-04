package com.empuci.school_mgt_system.common.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Slf4j
@Component
@ConditionalOnProperty(name = "spring.mail.host")
@RequiredArgsConstructor
public class MailConfigurationDiagnostic {

    private final MailProperties mailProperties;

    @PostConstruct
    public void inspect() {
        String username = mailProperties.getUsername();
        String password = mailProperties.getPassword();

        log.info("SMTP host: {}", mailProperties.getHost());
        log.info("SMTP port: {}", mailProperties.getPort());
        log.info("SMTP username: [{}]", username);
        log.info("SMTP password configured: {}",
                password != null && !password.isBlank());
        log.info("SMTP password length: {}",
                password == null ? 0 : password.length());
        log.info("SMTP password has surrounding whitespace: {}",
                password != null && !password.equals(password.strip()));
    }
}