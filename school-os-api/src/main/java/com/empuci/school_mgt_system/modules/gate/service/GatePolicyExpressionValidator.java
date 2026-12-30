package com.empuci.school_mgt_system.modules.gate.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

@Component
public class GatePolicyExpressionValidator {
    public static final int MAX_DEPTH = 6;
    public static final int MAX_CHILDREN = 32;
    public static final int MAX_NODES = 128;

    public boolean isValid(Map<String, Object> expression) {
        try {
            validateExpression(expression);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public void validateExpression(Map<String, Object> expression) {
        if (expression == null
                || !expression.keySet().equals(Set.of("schemaVersion", "root"))) {
            throw new IllegalArgumentException("Policy expression must contain only schemaVersion and root.");
        }
        if (!isStrictInteger(expression.get("schemaVersion"), 1)
                && !isStrictInteger(expression.get("schemaVersion"), 2)) {
            throw new IllegalArgumentException("Policy expression schemaVersion must be 1 or 2.");
        }
        Object root = expression.get("root");
        if (!(root instanceof Map<?, ?> rootMap)) {
            throw new IllegalArgumentException("Policy expression root must be an object.");
        }
        validateNode(rootMap, 1, new int[]{0});
    }

    private void validateNode(Map<?, ?> node, int depth, int[] nodeCount) {
        if (node == null || depth > MAX_DEPTH) {
            throw new IllegalArgumentException("Policy expression exceeds the maximum depth.");
        }
        nodeCount[0]++;
        if (nodeCount[0] > MAX_NODES) {
            throw new IllegalArgumentException("Policy expression exceeds the maximum node count.");
        }

        if (node.containsKey("op")) {
            if (!node.keySet().equals(Set.of("op", "children"))) {
                throw new IllegalArgumentException("Policy expression group contains unknown or missing fields.");
            }
            Object operator = node.get("op");
            if (!("AND".equals(operator) || "OR".equals(operator))) {
                throw new IllegalArgumentException("Policy expression operator must be AND or OR.");
            }
            Object childrenValue = node.get("children");
            if (!(childrenValue instanceof List<?> children)
                    || children.isEmpty()
                    || children.size() > MAX_CHILDREN) {
                throw new IllegalArgumentException("Policy expression groups require 1 to 32 children.");
            }
            for (Object child : children) {
                if (!(child instanceof Map<?, ?> childMap)) {
                    throw new IllegalArgumentException("Policy expression child must be an object.");
                }
                validateNode(childMap, depth + 1, nodeCount);
            }
            return;
        }

        Object type = node.get("type");
        if ("WHOLE_SCHOOL".equals(type)) {
            if (!node.keySet().equals(Set.of("type"))) {
                throw new IllegalArgumentException("Whole-school condition contains unknown fields.");
            }
            return;
        }
        if (Set.of("BRANCH", "CLASS", "SECTION", "STUDENT", "GUARDIAN").contains(type)) {
            if (!node.keySet().equals(Set.of("type", "id"))
                    || !(node.get("id") instanceof String id)
                    || id.isBlank()) {
                throw new IllegalArgumentException("Target condition requires a target id.");
            }
            try {
                UUID.fromString(id);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Target condition id must be a UUID.");
            }
            return;
        }
        if ("AGE_RANGE".equals(type)) {
            if (!node.keySet().equals(Set.of("type", "min", "max"))
                    && !node.keySet().equals(Set.of("type", "min"))
                    && !node.keySet().equals(Set.of("type", "max"))) {
                throw new IllegalArgumentException("Age-range condition contains unknown or missing fields.");
            }
            Integer minimum = validateAge(node.get("min"), "Age-range minimum");
            Integer maximum = validateAge(node.get("max"), "Age-range maximum");
            if (minimum != null && maximum != null && minimum > maximum) {
                throw new IllegalArgumentException("Age-range minimum must not exceed maximum.");
            }
            return;
        }

        if ("WEEKDAY".equals(type)) {
            if (!node.keySet().equals(Set.of("type", "values"))) {
                throw new IllegalArgumentException("Weekday condition contains unknown or missing fields.");
            }
            Object values = node.get("values");
            if (!(values instanceof List<?> weekdays)
                    || weekdays.isEmpty()
                    || weekdays.size() > 7) {
                throw new IllegalArgumentException("Weekday condition requires 1 to 7 weekdays.");
            }
            Set<Integer> distinct = new HashSet<>();
            for (Object weekday : weekdays) {
                Integer parsed = strictInteger(weekday);
                if (parsed == null || parsed < 1 || parsed > 7 || !distinct.add(parsed)) {
                    throw new IllegalArgumentException("Weekday values must be integers from 1 to 7.");
                }
            }
            return;
        }

        if ("SPECIFIC_DATE".equals(type)) {
            if (!node.keySet().equals(Set.of("type", "date"))) {
                throw new IllegalArgumentException("Specific-date condition contains unknown or missing fields.");
            }
            validateDate(node.get("date"), "Specific-date condition");
            return;
        }

        if ("DATE_RANGE".equals(type)) {
            if (!node.keySet().equals(Set.of("type", "start", "end"))) {
                throw new IllegalArgumentException("Date-range condition contains unknown or missing fields.");
            }
            LocalDate start = validateDate(node.get("start"), "Date-range start");
            LocalDate end = validateDate(node.get("end"), "Date-range end");
            if (start.isAfter(end)) {
                throw new IllegalArgumentException("Date-range start must be on or before end.");
            }
            return;
        }

        if ("TIME_RANGE".equals(type)) {
            if (!node.keySet().equals(Set.of("type", "start", "end"))) {
                throw new IllegalArgumentException("Time-range condition contains unknown or missing fields.");
            }
            validateTime(node.get("start"), "Time-range start");
            validateTime(node.get("end"), "Time-range end");
            return;
        }

        throw new IllegalArgumentException("Policy expression contains an unsupported condition type.");
    }

    private boolean isStrictInteger(Object value, int expected) {
        return value instanceof Integer integer && integer == expected;
    }

    private Integer strictInteger(Object value) {
        return value instanceof Integer integer ? integer : null;
    }

    private Integer validateAge(Object value, String description) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof Integer integer) || integer < 0 || integer > 120) {
            throw new IllegalArgumentException(description + " must be an integer from 0 to 120.");
        }
        return integer;
    }

    public boolean isValidParentExpression(Map<String, Object> expression) {
        if (!isValid(expression)) {
            return false;
        }
        Object root = expression.get("root");
        return !containsSchoolTargetLeaf(root);
    }

    private boolean containsSchoolTargetLeaf(Object node) {
        if (!(node instanceof Map<?, ?> map)) {
            return false;
        }
        if (map.containsKey("op")) {
            Object childrenValue = map.get("children");
            if (!(childrenValue instanceof List<?> children)) {
                return false;
            }
            for (Object child : children) {
                if (containsSchoolTargetLeaf(child)) {
                    return true;
                }
            }
            return false;
        }
        Object type = map.get("type");
        return Set.of(
                "WHOLE_SCHOOL", "BRANCH", "CLASS", "SECTION",
                "STUDENT", "GUARDIAN", "AGE_RANGE").contains(type);
    }

    private LocalDate validateDate(Object value, String description) {
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException(description + " must be an ISO date.");
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(description + " must be an ISO date.");
        }
    }

    private LocalTime validateTime(Object value, String description) {
        if (!(value instanceof String text)
                || !text.matches("^([01][0-9]|2[0-3]):[0-5][0-9]$")) {
            throw new IllegalArgumentException(description + " must use HH:mm 24-hour time.");
        }
        try {
            return LocalTime.parse(text);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(description + " must use HH:mm 24-hour time.");
        }
    }
}
