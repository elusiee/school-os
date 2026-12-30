package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentConflictQueryContractTest {

    @Test
    void publishedConflictQueriesExcludeAllVersionsOfTheCurrentAssessment() throws Exception {
        Query sessionsQuery = AssessmentSessionRepository.class
                .getMethod("findPublishedForBranchBetweenExcludingAssessment",
                        UUID.class, LocalDate.class, LocalDate.class, UUID.class)
                .getAnnotation(Query.class);
        Query candidatesQuery = AssessmentCandidateRepository.class
                .getMethod("findPublishedForBranchBetweenExcludingAssessment",
                        UUID.class, LocalDate.class, LocalDate.class, UUID.class)
                .getAnnotation(Query.class);

        assertThat(sessionsQuery.value()).contains("a.id <> :excludeAssessmentId")
                .doesNotContain("v.id <> :excludeVersionId");
        assertThat(candidatesQuery.value()).contains("a.id <> :excludeAssessmentId")
                .doesNotContain("v.id <> :excludeVersionId");
    }
}
