package com.empuci.school_mgt_system.modules.academic.questionbank.repository;

import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankQuestion;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = QuestionBankQuestionRepositoryPostgresIntegrationTest.JpaTestApplication.class)
@ActiveProfiles("questionbank-postgres-it")
@EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_QUESTION_BANK_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/(?:school_os_assessment_it_[0-9]{8}|school_os_curriculum_validation_20261223)")
class QuestionBankQuestionRepositoryPostgresIntegrationTest {

    private static final String TEST_ROLE = "school_os_flyway_test";
    private static final String ALLOWED_DATABASES =
            "jdbc:postgresql://127\\.0\\.0\\.1:5432/(?:school_os_assessment_it_[0-9]{8}|school_os_curriculum_validation_20261223)";

    @Autowired
    private QuestionBankQuestionRepository questionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void isolatedDatabaseProperties(DynamicPropertyRegistry registry) {
        String url = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_PASSWORD");

        if (!url.matches(ALLOWED_DATABASES)) {
            throw new IllegalStateException("Question Bank PostgreSQL test requires its isolated loopback database.");
        }
        if (!TEST_ROLE.equals(username)) {
            throw new IllegalStateException("Question Bank PostgreSQL test requires the dedicated test database role.");
        }

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.hikari.read-only", () -> true);
        registry.add("spring.flyway.enabled", () -> false);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.open-in-view", () -> false);
    }

    @Test
    @Transactional(readOnly = true)
    void executesSearchWithPostgresTextColumns() {
        assertThat(jdbcTemplate.queryForObject("select current_database()", String.class))
                .matches("school_os_(assessment_it_[0-9]{8}|curriculum_validation_20261223)");
        assertThat(jdbcTemplate.queryForObject("select current_user", String.class)).isEqualTo(TEST_ROLE);

        Page<QuestionBankQuestion> result = search(
                null, null, null, null, null, false, false, "%capital%");

        assertThat(result.getContent()).isEmpty();
    }

    @Test
    @Transactional(readOnly = true)
    void executesDifficultyCurriculumAndVisibilityFiltersOnPostgres() {
        Page<QuestionBankQuestion> result = search(
                UUID.randomUUID(),
                UUID.randomUUID(),
                QuestionType.SINGLE_CHOICE,
                "hard",
                UUID.randomUUID(),
                true,
                true,
                "%algebra%");

        assertThat(result.getContent()).isEmpty();
    }

    private Page<QuestionBankQuestion> search(
            UUID subjectId,
            UUID classId,
            QuestionType questionType,
            String difficulty,
            UUID topicId,
            boolean allBranchShares,
            boolean includeResourceIds,
            String searchPattern) {
        return questionRepository.searchVisible(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                allBranchShares,
                includeResourceIds,
                List.of(UUID.randomUUID()),
                subjectId,
                classId,
                questionType,
                difficulty,
                topicId,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                searchPattern,
                PageRequest.of(0, 20));
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must point to the isolated Question Bank test database.");
        }
        return value;
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = QuestionBankQuestion.class)
    @EnableJpaRepositories(basePackageClasses = QuestionBankQuestionRepository.class)
    static class JpaTestApplication {
    }
}
