package com.empuci.school_mgt_system.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;

@Configuration
@Profile("migrate")
public class FlywayConfig {

    @Bean(initMethod="migrate")
    public Flyway schoolFlyway(
            @Qualifier("schoolDataSource")
            DataSource dataSource
    ) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();
    }

    @Bean(initMethod="migrate")
    public Flyway adminFlyway(
            @Qualifier("adminDataSource")
            DataSource dataSource
    ) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration-admin")
                .load();
    }
}
