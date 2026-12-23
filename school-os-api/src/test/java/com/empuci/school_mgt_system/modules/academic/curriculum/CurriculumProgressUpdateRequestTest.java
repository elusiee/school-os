package com.empuci.school_mgt_system.modules.academic.curriculum;

import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumProgressUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurriculumProgressUpdateRequestTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void acceptsPendingAsADistinctStatusAndOptionalProgressNote() throws Exception {
        CurriculumProgressUpdateRequest request = objectMapper.readValue(
                """
                        {"status":"PENDING","expectedVersion":0,"note":"Waiting for materials"}
                        """,
                CurriculumProgressUpdateRequest.class);

        assertThat(request.status()).isEqualTo(CurriculumProgressStatus.PENDING);
        assertThat(request.note()).isEqualTo("Waiting for materials");
    }

    @Test
    void rejectsUnknownProgressStatusInsteadOfMappingItToAnotherStatus() {
        assertThatThrownBy(() -> objectMapper.readValue(
                """
                        {"status":"DELAYED","expectedVersion":0}
                        """,
                CurriculumProgressUpdateRequest.class))
                .isInstanceOf(com.fasterxml.jackson.core.JsonProcessingException.class);
    }
}
