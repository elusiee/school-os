package com.empuci.school_mgt_system.modules.grading.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentConfigRepositoryFetchGraphTest {

    @Test
    void lockLookupFetchesAssociationsUsedByTheDetachedResponse() throws NoSuchMethodException {
        Method lookup = AssessmentConfigRepository.class
                .getMethod("findForUpdateById", UUID.class);
        EntityGraph entityGraph = lookup.getAnnotation(EntityGraph.class);

        assertThat(entityGraph).isNotNull();
        assertThat(entityGraph.attributePaths())
                .containsExactlyInAnyOrder("term", "subject", "classes", "academicSession");
    }
}
