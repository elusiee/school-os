package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentSessionRepositoryFetchGraphTest {

    @Test
    void detailedLookupFetchesVersionAssessmentScope() throws NoSuchMethodException {
        Method lookup = AssessmentSessionRepository.class
                .getMethod("findDetailedById", UUID.class);
        EntityGraph entityGraph = lookup.getAnnotation(EntityGraph.class);

        assertThat(entityGraph).isNotNull();
        assertThat(entityGraph.attributePaths()).contains(
                "version",
                "version.assessment",
                "version.assessment.organization",
                "version.assessment.branch");
    }
}
