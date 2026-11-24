package com.empuci.school_mgt_system;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
		"app.datasource.school.hikari.maximum-pool-size=5",
		"app.datasource.school.hikari.minimum-idle=1",
		"app.datasource.admin.hikari.maximum-pool-size=2",
		"app.datasource.admin.hikari.minimum-idle=1",
		"server.tomcat.threads.max=100",
		"server.tomcat.processor-cache=100"
})
@ActiveProfiles("dev")
class SchoolMgtSystemApplicationTests {

	@MockitoBean(name = "schoolFlyway")
	private Flyway schoolFlyway;

	@MockitoBean(name = "adminFlyway")
	private Flyway adminFlyway;

	@Test
	void contextLoads() {
	}

}
