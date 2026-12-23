package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentOperationsController;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentOperationsCsvTest {

    @Test
    void escapesCsvCellsAndFormulaPrefixes() {
        assertThat(AssessmentOperationsController.csvEscape("=SUM(A1:A2)"))
                .isEqualTo("'=SUM(A1:A2)");
        assertThat(AssessmentOperationsController.csvEscape("+text"))
                .isEqualTo("'+text");
        assertThat(AssessmentOperationsController.csvEscape("quoted, \"value\""))
                .isEqualTo("\"quoted, \"\"value\"\"\"");
        assertThat(AssessmentOperationsController.csvEscape("normal"))
                .isEqualTo("normal");
    }
}
