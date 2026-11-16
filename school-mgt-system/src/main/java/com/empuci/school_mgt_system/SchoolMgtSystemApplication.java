package com.empuci.school_mgt_system;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableSpringDataWebSupport(pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO)
@EnableRedisRepositories(basePackages = "com.empuci.school_mgt_system.redis")
public class SchoolMgtSystemApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(SchoolMgtSystemApplication.class);
		if (isMigrationProfile()) {
			application.setWebApplicationType(WebApplicationType.NONE);
		}
		ConfigurableApplicationContext context = application.run(args);
		if (isMigrationProfile()) {
			int exitCode = SpringApplication.exit(context);
			System.exit(exitCode);
		}
	}

	private static boolean isMigrationProfile() {
		String activeProfile = System.getProperty(
				"spring.profiles.active",
				System.getenv("SPRING_PROFILES_ACTIVE")
		);
		return activeProfile != null
				&& java.util.Arrays.stream(activeProfile.split(","))
				.map(String::trim)
				.anyMatch("migrate"::equals);
	}

}
