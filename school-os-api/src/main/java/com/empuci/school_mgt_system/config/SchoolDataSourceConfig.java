package com.empuci.school_mgt_system.config;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ResourceLoader;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypesScanner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import com.zaxxer.hikari.HikariDataSource;

@Configuration
@EnableTransactionManagement
@EntityScan(basePackages = {
        "com.empuci.school_mgt_system.modules.identity.entity",
        "com.empuci.school_mgt_system.modules.assignment.entity",
        "com.empuci.school_mgt_system.modules.academic.entity",
        "com.empuci.school_mgt_system.modules.academic.curriculum.entity",
        "com.empuci.school_mgt_system.modules.academic.questionbank.entity",
        "com.empuci.school_mgt_system.modules.academic.timetable.entity",
        "com.empuci.school_mgt_system.modules.academic.assessment.entity",
        "com.empuci.school_mgt_system.modules.academic.scheduling.entity",
        "com.empuci.school_mgt_system.modules.student.entity",
        "com.empuci.school_mgt_system.modules.finance.entity",
        "com.empuci.school_mgt_system.modules.staff.entity",
        "com.empuci.school_mgt_system.modules.audit.entity",
        "com.empuci.school_mgt_system.modules.communication.entity",
        "com.empuci.school_mgt_system.modules.grading.entity",
        "com.empuci.school_mgt_system.modules.library.entity",
        "com.empuci.school_mgt_system.modules.organization.entity",
        "com.empuci.school_mgt_system.modules.media.entity",
        "com.empuci.school_mgt_system.modules.forms.entity",
        "com.empuci.school_mgt_system.modules.support.entity",
        "com.empuci.school_mgt_system.modules.reports.entity",
        "com.empuci.school_mgt_system.modules.legal.entity",
        "com.empuci.school_mgt_system.modules.gate.entity",
        "com.empuci.school_mgt_system.modules.hostel.entity",
        "com.empuci.school_mgt_system.modules.transport.entity",
        "com.empuci.school_mgt_system.modules.reportcarddesigner.entity",
        "com.empuci.school_mgt_system.modules.careers.candidate.entity",
        "com.empuci.school_mgt_system.modules.careers.vacancy.entity",
        "com.empuci.school_mgt_system.modules.careers.application.entity",
        "com.empuci.school_mgt_system.modules.careers.offer.entity",
        "com.empuci.school_mgt_system.modules.careers.interview.entity",
        "com.empuci.school_mgt_system.modules.careers.evaluation.entity",
        "com.empuci.school_mgt_system.modules.careers.onboarding.entity",
        "com.empuci.school_mgt_system.common.notification",
        "com.empuci.school_mgt_system.common.notification.model",
        "com.empuci.school_mgt_system.common.modulesettings",
        "com.empuci.school_mgt_system.common.idempotency",
        "com.empuci.school_mgt_system.common.outbox"
})
@EnableJpaRepositories(
        basePackages = {
                "com.empuci.school_mgt_system.modules.identity.repository",
                "com.empuci.school_mgt_system.modules.assignment.repository",
                "com.empuci.school_mgt_system.modules.academic.repository",
                "com.empuci.school_mgt_system.modules.academic.curriculum.repository",
                "com.empuci.school_mgt_system.modules.academic.questionbank.repository",
                "com.empuci.school_mgt_system.modules.academic.timetable.repository",
                "com.empuci.school_mgt_system.modules.academic.assessment.repository",
                "com.empuci.school_mgt_system.modules.academic.scheduling.repository",
                "com.empuci.school_mgt_system.modules.student.repository",
                "com.empuci.school_mgt_system.modules.finance.repository",
                "com.empuci.school_mgt_system.modules.staff.repository",
                "com.empuci.school_mgt_system.modules.audit.repository",
                "com.empuci.school_mgt_system.modules.communication.repository",
                "com.empuci.school_mgt_system.modules.grading.repository",
                "com.empuci.school_mgt_system.modules.library.repository",
                "com.empuci.school_mgt_system.modules.organization.repository",
                "com.empuci.school_mgt_system.modules.media.repository",
                "com.empuci.school_mgt_system.modules.forms.repository",
                "com.empuci.school_mgt_system.modules.support.repository",
                "com.empuci.school_mgt_system.modules.reports.repository",
                "com.empuci.school_mgt_system.modules.legal.repository",
                "com.empuci.school_mgt_system.modules.gate.repository",
                "com.empuci.school_mgt_system.modules.hostel.repository",
                "com.empuci.school_mgt_system.modules.transport.repository",
                "com.empuci.school_mgt_system.modules.reportcarddesigner.repository",
                "com.empuci.school_mgt_system.modules.careers.candidate.repository",
                "com.empuci.school_mgt_system.modules.careers.vacancy.repository",
                "com.empuci.school_mgt_system.modules.careers.application.repository",
                "com.empuci.school_mgt_system.modules.careers.offer.repository",
                "com.empuci.school_mgt_system.modules.careers.interview.repository",
                "com.empuci.school_mgt_system.modules.careers.evaluation.repository",
                "com.empuci.school_mgt_system.modules.careers.onboarding.repository",
                "com.empuci.school_mgt_system.common.repository",
                "com.empuci.school_mgt_system.common.notification",
                "com.empuci.school_mgt_system.common.modulesettings",
                "com.empuci.school_mgt_system.common.idempotency",
                "com.empuci.school_mgt_system.common.outbox"
        },
        entityManagerFactoryRef = "schoolEntityManagerFactory",
        transactionManagerRef = "schoolTransactionManager"
)
public class SchoolDataSourceConfig {

    private static final String[] SCHOOL_ENTITY_PACKAGES = {
            "com.empuci.school_mgt_system.modules.identity.entity",
            "com.empuci.school_mgt_system.modules.assignment.entity",
            "com.empuci.school_mgt_system.modules.academic.entity",
            "com.empuci.school_mgt_system.modules.academic.curriculum.entity",
            "com.empuci.school_mgt_system.modules.academic.questionbank.entity",
            "com.empuci.school_mgt_system.modules.academic.timetable.entity",
            "com.empuci.school_mgt_system.modules.academic.assessment.entity",
            "com.empuci.school_mgt_system.modules.academic.scheduling.entity",
            "com.empuci.school_mgt_system.modules.student.entity",
            "com.empuci.school_mgt_system.modules.finance.entity",
            "com.empuci.school_mgt_system.modules.staff.entity",
            "com.empuci.school_mgt_system.modules.audit.entity",
            "com.empuci.school_mgt_system.modules.communication.entity",
            "com.empuci.school_mgt_system.modules.grading.entity",
            "com.empuci.school_mgt_system.modules.library.entity",
            "com.empuci.school_mgt_system.modules.organization.entity",
            "com.empuci.school_mgt_system.modules.media.entity",
            "com.empuci.school_mgt_system.modules.forms.entity",
            "com.empuci.school_mgt_system.modules.support.entity",
            "com.empuci.school_mgt_system.modules.reports.entity",
            "com.empuci.school_mgt_system.modules.legal.entity",
            "com.empuci.school_mgt_system.modules.gate.entity",
            "com.empuci.school_mgt_system.modules.hostel.entity",
        "com.empuci.school_mgt_system.modules.transport.entity",
            "com.empuci.school_mgt_system.modules.reportcarddesigner.entity",
            "com.empuci.school_mgt_system.modules.careers.candidate.entity",
            "com.empuci.school_mgt_system.modules.careers.vacancy.entity",
            "com.empuci.school_mgt_system.modules.careers.application.entity",
            "com.empuci.school_mgt_system.modules.careers.offer.entity",
            "com.empuci.school_mgt_system.modules.careers.interview.entity",
            "com.empuci.school_mgt_system.modules.careers.evaluation.entity",
            "com.empuci.school_mgt_system.modules.careers.onboarding.entity",
            "com.empuci.school_mgt_system.common.notification",
            "com.empuci.school_mgt_system.common.notification.model",
            "com.empuci.school_mgt_system.common.modulesettings",
            "com.empuci.school_mgt_system.common.idempotency",
            "com.empuci.school_mgt_system.common.outbox"
    };

    @Bean
    @Primary
    @ConfigurationProperties("app.datasource.school")
    public DataSourceProperties schoolDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    @ConfigurationProperties("app.datasource.school.hikari")
    public HikariDataSource schoolDataSource(
            @Qualifier("schoolDataSourceProperties") DataSourceProperties properties
    ) {
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    public PersistenceManagedTypes schoolManagedTypes(ResourceLoader resourceLoader) {
        return new PersistenceManagedTypesScanner(resourceLoader)
                .scan(SCHOOL_ENTITY_PACKAGES);
    }

    @Bean
    @Primary
    public LocalContainerEntityManagerFactoryBean schoolEntityManagerFactory(
            EntityManagerFactoryBuilder builder,
            @Qualifier("schoolDataSource") DataSource dataSource,
            @Qualifier("schoolManagedTypes") PersistenceManagedTypes schoolManagedTypes
    ) {
        return builder
                .dataSource(dataSource)
                .managedTypes(schoolManagedTypes)
                .persistenceUnit("school")
                .build();
    }

    @Bean
    @Primary
    public PlatformTransactionManager schoolTransactionManager(
            @Qualifier("schoolEntityManagerFactory") EntityManagerFactory entityManagerFactory
    ) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}