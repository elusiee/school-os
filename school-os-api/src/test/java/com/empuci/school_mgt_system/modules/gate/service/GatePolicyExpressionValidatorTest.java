package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GatePolicyExpressionValidatorTest {
    private final GatePolicyExpressionValidator validator = new GatePolicyExpressionValidator();

    @Test
    void acceptsNestedAndOrWithBranchLocalOvernightSchedule() {
        Map<String, Object> expression = Map.of(
                "schemaVersion", 1,
                "root", Map.of(
                        "op", "AND",
                        "children", List.of(
                                Map.of("type", "WEEKDAY", "values", List.of(1, 3, 5)),
                                Map.of(
                                        "op", "OR",
                                        "children", List.of(
                                                Map.of("type", "TIME_RANGE", "start", "22:00", "end", "06:00"),
                                                Map.of("type", "SPECIFIC_DATE", "date", "2026-12-28")
                                        )
                                )
                        )
                )
        );

        assertThat(validator.isValid(expression)).isTrue();
    }

    @Test
    void acceptsInclusiveStartAndExclusiveEndDateRange() {
        Map<String, Object> expression = Map.of(
                "schemaVersion", 1,
                "root", Map.of(
                        "type", "DATE_RANGE",
                        "start", "2026-12-01",
                        "end", "2026-12-31"
                )
        );

        assertThat(validator.isValid(expression)).isTrue();
    }

    @Test
    void rejectsUnknownOperatorUnknownFieldAndInvalidDate() {
        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1,
                "root", Map.of("op", "XOR", "children", List.of(
                        Map.of("type", "WEEKDAY", "values", List.of(1))
                ))
        ))).isFalse();

        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1,
                "root", Map.of("type", "WEEKDAY", "values", List.of(1), "unexpected", true)
        ))).isFalse();

        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1,
                "root", Map.of("type", "SPECIFIC_DATE", "date", "2026-02-31")
        ))).isFalse();
    }

    @Test
    void rejectsDuplicateWeekdaysAndNonIntegerSchemaOrWeekdayValues() {
        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1,
                "root", Map.of("type", "WEEKDAY", "values", List.of(1, 1))
        ))).isFalse();

        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1.0,
                "root", Map.of("type", "WEEKDAY", "values", List.of(1))
        ))).isFalse();

        assertThat(validator.isValid(Map.of(
                "schemaVersion", 1,
                "root", Map.of("type", "WEEKDAY", "values", List.of(1.0))
        ))).isFalse();
    }

    @Test
    void rejectsExpressionsBeyondDepthAndNodeLimits() {
        Object root = Map.of("type", "WEEKDAY", "values", List.of(1));
        for (int depth = 0; depth < 7; depth++) {
            root = Map.of("op", "AND", "children", List.of(root));
        }
        Map<String, Object> deep = new LinkedHashMap<>();
        deep.put("schemaVersion", 1);
        deep.put("root", root);
        assertThat(validator.isValid(deep)).isFalse();

        List<Object> manyNodes = new ArrayList<>();
        for (int index = 0; index < 129; index++) {
            manyNodes.add(Map.of("type", "WEEKDAY", "values", List.of(1)));
        }
        Map<String, Object> large = Map.of(
                "schemaVersion", 1,
                "root", Map.of("op", "OR", "children", manyNodes)
        );
        assertThatThrownBy(() -> validator.validateExpression(large))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsSchemaV2NestedTargetAndConditionGrouping() {
        Map<String, Object> expression = Map.of(
                "schemaVersion", 2,
                "root", Map.of(
                        "op", "AND",
                        "children", List.of(
                                Map.of("type", "AGE_RANGE", "min", 10, "max", 12),
                                Map.of(
                                        "op", "OR",
                                        "children", List.of(
                                                Map.of("type", "CLASS", "id", "00000000-0000-4000-8000-000000000001"),
                                                Map.of("type", "CLASS", "id", "00000000-0000-4000-8000-000000000002")
                                        )
                                )
                        )
                )
        );

        assertThat(validator.isValid(expression)).isTrue();
        assertThat(validator.isValidParentExpression(expression)).isFalse();
    }
}
