package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.BootstrapDiagnostics;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableScheduling
@EnableSpringDataWebSupport(pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO)
@EnableRedisRepositories(basePackages = "com.empuci.school_mgt_system.redis")
public class SchoolMgtSystemApplication {

    private static final String BOOTSTRAP_COMMAND = "--app.command=bootstrap-platform-admin";

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(SchoolMgtSystemApplication.class);
        boolean oneShotCommand = isOneShotCommand(args);
        boolean shortLived = isMigrationProfile() || oneShotCommand;

        if (shortLived) {
            application.setWebApplicationType(WebApplicationType.NONE);
        }

        BootstrapDiagnostics.logJvmMemory();

        ConfigurableApplicationContext context = null;
        try {
            context = application.run(args);
            if (shortLived) {
                int exitCode = SpringApplication.exit(context);
                // Async file appenders must be flushed before System.exit so a
                // non-zero one-shot exit is fully visible in CI container logs.
                BootstrapDiagnostics.flushLogs();
                System.exit(exitCode);
            }
        } catch (RuntimeException | Error failure) {
            BootstrapDiagnostics.flushLogs();
            throw failure;
        }
    }

    private static boolean isOneShotCommand(String[] args) {
        return Arrays.asList(args).contains(BOOTSTRAP_COMMAND);
    }

    private static boolean isMigrationProfile() {
        String activeProfile = System.getProperty(
                "spring.profiles.active",
                System.getenv("SPRING_PROFILES_ACTIVE")
        );
        return activeProfile != null
                && Arrays.stream(activeProfile.split(","))
                .map(String::trim)
                .anyMatch("migrate"::equals);
    }
}
