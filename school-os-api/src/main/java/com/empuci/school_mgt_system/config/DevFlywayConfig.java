package com.empuci.school_mgt_system.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;

/**
 * Local-development Flyway wiring. Activates only under the "dev" profile.
 *
 * <p>Runs both school and admin migrations on every dev boot, so IntelliJ Run
 * applies pending V-migrations automatically before Hibernate validates the
 * schema (spring.jpa.hibernate.ddl-auto=validate). This removes the need to
 * run the "migrate" profile locally; that profile remains the deployment path.
 *
 * <p>Ordering: Spring Boot's normal Flyway auto-configuration registers a
 * depends-on post-processor that would force EMFs to wait for Flyway. Because
 * the base file sets spring.flyway.enabled=false, that auto-config is off, so
 * the BeanFactoryPostProcessor below re-establishes the same guarantee for both
 * the school and admin EntityManagerFactory beans.
 *
 * <p>Caveat: if SchoolDataSourceConfig / AdminDataSourceConfig ever rename the
 * EMF beans, update the mappings in flywayDependsOnPostProcessor accordingly.
 */
@Configuration
@Profile("dev")
public class DevFlywayConfig {

    @Bean(initMethod = "migrate")
    public Flyway schoolFlyway(@Qualifier("schoolDataSource") DataSource dataSource) {
        return Flyway.configure()
                .dataSource(dataSource)
                // Local dev DBs may carry applied migrations from other branches not present locally (e.g. V72..V95);
                // keep strict validation in FlywayConfig (@Profile("migrate")) while allowing local dev boots to proceed.
                .ignoreMigrationPatterns("*:missing")
                .locations("classpath:db/migration")
                .load();
    }

    @Bean(initMethod = "migrate")
    public Flyway adminFlyway(@Qualifier("adminDataSource") DataSource dataSource) {
        return Flyway.configure()
                .dataSource(dataSource)
//                .outOfOrder(true)
                .locations("classpath:db/migration-admin")
                .load();
    }

    /**
     * Static so Spring can invoke it without instantiating the enclosing
     * @Configuration class — required for BeanFactoryPostProcessors to run
     * before any singleton is created.
     */
    @Bean
    public static BeanFactoryPostProcessor flywayDependsOnPostProcessor() {
        return beanFactory -> {
            String[][] mappings = {
                    {"schoolEntityManagerFactory", "schoolFlyway"},
                    {"adminEntityManagerFactory",  "adminFlyway"}
            };
            for (String[] mapping : mappings) {
                String emfName    = mapping[0];
                String flywayName = mapping[1];
                if (!beanFactory.containsBeanDefinition(emfName)) {
                    continue;
                }
                BeanDefinition bd = beanFactory.getBeanDefinition(emfName);
                String[] existing = bd.getDependsOn();
                String[] updated;
                if (existing == null || existing.length == 0) {
                    updated = new String[]{ flywayName };
                } else {
                    updated = new String[existing.length + 1];
                    System.arraycopy(existing, 0, updated, 0, existing.length);
                    updated[existing.length] = flywayName;
                }
                bd.setDependsOn(updated);
            }
        };
    }
}