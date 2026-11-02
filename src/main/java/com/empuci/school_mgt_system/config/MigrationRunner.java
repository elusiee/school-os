package com.empuci.school_mgt_system.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("migrate")
public class MigrationRunner {

    @Bean
    CommandLineRunner migrateDatabases(Flyway schoolFlyway, Flyway adminFlyway) {
        return args -> {
            schoolFlyway.migrate();
            adminFlyway.migrate();
        };
    }
}
