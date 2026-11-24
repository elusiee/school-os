package com.empuci.school_mgt_system.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/** Use the SCHOOL database, never the platform administration database. */
@Configuration
public class AttendanceSyncJdbcConfig {
    @Bean
    @Primary
    public JdbcTemplate schoolJdbcTemplate(@Qualifier("schoolDataSource") DataSource schoolDataSource) {
        return new JdbcTemplate(schoolDataSource);
    }
}
