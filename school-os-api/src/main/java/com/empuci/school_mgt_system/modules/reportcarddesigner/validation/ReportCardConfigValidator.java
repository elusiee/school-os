package com.empuci.school_mgt_system.modules.reportcarddesigner.validation;

import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Validates and normalises report-card template configuration. Only controlled enums, colour values
 * and plain text are accepted: arbitrary HTML, CSS, JavaScript and executable markup are rejected.
 */
@Component
public class ReportCardConfigValidator {

    public static final List<String> SECTION_KEYS = List.of(
            "SCHOOL_HEADER", "SESSION_TERM", "STUDENT_PROFILE", "ACADEMIC_RESULTS", "ACADEMIC_SUMMARY",
            "GRADING_LEGEND", "ATTENDANCE", "AFFECTIVE_ASSESSMENT", "PSYCHOMOTOR_ASSESSMENT",
            "TEACHER_REMARKS", "PRINCIPAL_REMARKS", "SIGNATURES", "STAMP", "WATERMARK", "NEXT_TERM",
            "FOOTER", "CUSTOM_SECTIONS");

    public static final List<String> STUDENT_FIELDS = List.of(
            "NAME", "ADMISSION_NUMBER", "PHOTO", "CLASS", "SECTION", "GENDER", "DATE_OF_BIRTH",
            "AGE", "SESSION", "TERM");

    public static final List<String> SUMMARY_FIELDS = List.of(
            "TOTAL", "AVERAGE", "PERCENTAGE", "POSITION", "CLASS_SIZE", "SUBJECT_COUNT", "GPA");

    public static final List<String> SIGNATURE_ROLES = List.of(
            "CLASS_TEACHER", "SUBJECT_TEACHER", "PRINCIPAL", "HEAD_TEACHER", "OTHER");

    private static final Map<String, List<String>> ENUMS = Map.ofEntries(
            Map.entry("pageSize", List.of("A4", "LETTER")),
            Map.entry("orientation", List.of("PORTRAIT", "LANDSCAPE")),
            Map.entry("margin", List.of("COMPACT", "NORMAL", "WIDE")),
            Map.entry("sectionSpacing", List.of("COMPACT", "NORMAL", "SPACIOUS")),
            Map.entry("layoutPreset", List.of("COMPACT", "COMFORTABLE", "SPACIOUS")),
            Map.entry("font", List.of("INTER", "BRICOLAGE", "SERIF")),
            Map.entry("fontSize", List.of("SMALL", "NORMAL", "LARGE")),
            Map.entry("headerStyle", List.of("BANNER", "MINIMAL", "CENTERED")),
            Map.entry("footerStyle", List.of("SIMPLE", "DETAILED", "NONE")),
            Map.entry("tableStyle", List.of("PLAIN", "STRIPED", "BORDERED")),
            Map.entry("borderStyle", List.of("NONE", "LIGHT", "STRONG")),
            Map.entry("dividerStyle", List.of("SOLID", "DASHED", "NONE")),
            Map.entry("signatureLayout", List.of("TWO_COLUMN", "THREE_COLUMN", "STACKED")),
            Map.entry("logoPlacement", List.of("LEFT", "CENTER", "RIGHT", "NONE")));

    private static final List<String> COLOURS = List.of("primaryColor", "secondaryColor", "accentColor");

    /** Returns a normalised copy with defaults filled in. Never mutates the caller's map. */
    public Map<String, Object> validate(Map<String, Object> raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Template configuration is required.");
        }
        Map<String, Object> src = new LinkedHashMap<>(raw);
        Map<String, Object> out = new LinkedHashMap<>();

        out.put("pageSize", enumValue(src, "pageSize", "A4"));
        out.put("orientation", enumValue(src, "orientation", "PORTRAIT"));
        out.put("margin", enumValue(src, "margin", "NORMAL"));
        out.put("sectionSpacing", enumValue(src, "sectionSpacing", "NORMAL"));
        out.put("layoutPreset", enumValue(src, "layoutPreset", "COMFORTABLE"));
        out.put("font", enumValue(src, "font", "INTER"));
        out.put("fontSize", enumValue(src, "fontSize", "NORMAL"));
        out.put("headerStyle", enumValue(src, "headerStyle", "BANNER"));
        out.put("footerStyle", enumValue(src, "footerStyle", "SIMPLE"));
        out.put("tableStyle", enumValue(src, "tableStyle", "STRIPED"));
        out.put("borderStyle", enumValue(src, "borderStyle", "LIGHT"));
        out.put("dividerStyle", enumValue(src, "dividerStyle", "SOLID"));
        out.put("signatureLayout", enumValue(src, "signatureLayout", "TWO_COLUMN"));
        out.put("logoPlacement", enumValue(src, "logoPlacement", "LEFT"));
        for (String colour : COLOURS) {
            String fallback = "primaryColor".equals(colour) ? "#0B1F1C"
                    : "secondaryColor".equals(colour) ? "#6B7280" : "#0E7490";
            out.put(colour, colour(src, colour, fallback));
        }

        out.put("sections", sections(src.get("sections")));
        out.put("studentFields", listField(src, "studentFields", STUDENT_FIELDS,
                List.of("NAME", "ADMISSION_NUMBER", "CLASS", "GENDER", "DATE_OF_BIRTH", "SESSION", "TERM")));

        Map<String, Object> academic = map(src.get("academicResults"), "academicResults");
        out.put("academicResults", Map.of(
                "showAssessments", bool(academic, "showAssessments", true),
                "showTotal", bool(academic, "showTotal", true),
                "showGrade", bool(academic, "showGrade", true),
                "showRemark", bool(academic, "showRemark", false),
                "showTeacher", bool(academic, "showTeacher", false)));

        out.put("summaryFields", listField(src, "summaryFields", SUMMARY_FIELDS,
                List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT")));

        out.put("gradingLegend", gradingLegend(src.get("gradingLegend")));
        out.put("attendance", toggles(src.get("attendance"), List.of("enabled", "showDays", "showRate"),
                Map.of("enabled", true, "showDays", true, "showRate", true)));
        out.put("teacherRemarks", toggles(src.get("teacherRemarks"), List.of("enabled"), Map.of("enabled", true)));
        out.put("principalRemarks", toggles(src.get("principalRemarks"), List.of("enabled"), Map.of("enabled", true)));
        out.put("signatures", signatures(src.get("signatures")));
        out.put("stamp", toggles(src.get("stamp"), List.of("enabled", "showImage"),
                Map.of("enabled", true, "showImage", true)));
        out.put("watermark", watermark(src.get("watermark")));
        out.put("nextTerm", textBlock(src.get("nextTerm"), false));
        out.put("footer", footer(src.get("footer")));
        out.put("traitCategories", idList(src, "traitCategories"));
        out.put("customSections", idList(src, "customSections"));
        out.put("schoolIdentity", toggles(src.get("schoolIdentity"),
                List.of("showName", "showLogo", "showAddress", "showContact", "showMotto", "showBranch"),
                Map.of("showName", true, "showLogo", true, "showAddress", true, "showContact", true,
                        "showMotto", true, "showBranch", false)));
        return out;
    }

    private List<Map<String, Object>> sections(Object value) {
        if (value == null) {
            List<Map<String, Object>> defaults = new ArrayList<>();
            int i = 0;
            for (String key : SECTION_KEYS) {
                defaults.add(new LinkedHashMap<>(Map.of("key", key, "enabled", true, "order", i++)));
            }
            return defaults;
        }
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalArgumentException("sections must be a non-empty list.");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int order = 0;
        for (Object item : list) {
            Map<String, Object> section = map(item, "section");
            String key = text(section.get("key"), 60, true);
            if (!SECTION_KEYS.contains(key)) {
                throw new IllegalArgumentException("Unsupported report-card section: " + key);
            }
            if (!seen.add(key)) {
                throw new IllegalArgumentException("Duplicate report-card section: " + key);
            }
            Map<String, Object> normalised = new LinkedHashMap<>();
            normalised.put("key", key);
            normalised.put("enabled", section.get("enabled") == null || Boolean.parseBoolean(String.valueOf(section.get("enabled"))));
            normalised.put("order", order++);
            Object title = section.get("title");
            normalised.put("title", title == null ? null : text(title, 120, false));
            Object settings = section.get("settings");
            normalised.put("settings", settings == null ? Map.of() : map(settings, "section.settings"));
            result.add(normalised);
        }
        return result;
    }

    private Map<String, Object> gradingLegend(Object value) {
        Map<String, Object> src = map(value, "gradingLegend");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", bool(src, "enabled", true));
        out.put("showRange", bool(src, "showRange", true));
        out.put("showDescription", bool(src, "showDescription", true));
        out.put("note", src.get("note") == null ? null : text(src.get("note"), 500, false));
        return out;
    }

    private List<Map<String, Object>> signatures(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of(
                    signature("CLASS_TEACHER", "Class teacher"),
                    signature("PRINCIPAL", "Principal"));
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            Map<String, Object> sig = map(item, "signature");
            String role = enumString(sig.get("role"), SIGNATURE_ROLES, "role");
            result.add(Map.of(
                    "role", role,
                    "label", text(sig.get("label"), 80, true),
                    "enabled", sig.get("enabled") == null || Boolean.parseBoolean(String.valueOf(sig.get("enabled")))));
        }
        return result;
    }

    private Map<String, Object> signature(String role, String label) {
        return Map.of("role", role, "label", label, "enabled", true);
    }

    private Map<String, Object> watermark(Object value) {
        Map<String, Object> src = map(value, "watermark");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", bool(src, "enabled", false));
        out.put("text", src.get("text") == null ? null : text(src.get("text"), 80, false));
        Object placement = src.get("placement");
        out.put("placement", placement == null ? "CENTER"
                : enumString(placement, List.of("CENTER", "DIAGONAL", "TOP_RIGHT"), "watermark.placement"));
        Object opacity = src.get("opacity");
        double o = opacity == null ? 0.08 : number(opacity, "watermark.opacity");
        if (o < 0.03 || o > 0.3) throw new IllegalArgumentException("watermark.opacity must be between 0.03 and 0.3");
        out.put("opacity", o);
        return out;
    }

    private Map<String, Object> footer(Object value) {
        Map<String, Object> src = map(value, "footer");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", bool(src, "enabled", true));
        out.put("showPageNumber", bool(src, "showPageNumber", true));
        out.put("text", src.get("text") == null ? null : text(src.get("text"), 300, false));
        return out;
    }

    private Map<String, Object> textBlock(Object value, boolean required) {
        Map<String, Object> src = map(value, "textBlock");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", bool(src, "enabled", false));
        Object text = src.get("text");
        out.put("text", text == null ? null : text(text, 2000, false));
        if (required && out.get("text") == null) throw new IllegalArgumentException("Text content is required.");
        return out;
    }

    private Map<String, Object> toggles(Object value, List<String> keys, Map<String, Boolean> defaults) {
        Map<String, Object> src = map(value, "settings");
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : keys) out.put(key, bool(src, key, defaults.getOrDefault(key, Boolean.TRUE)));
        return out;
    }

    private List<String> listField(Map<String, Object> src, String key, List<String> allowed, List<String> defaults) {
        Object raw = src.get(key);
        if (raw == null) return defaults;
        if (!(raw instanceof List<?> list)) throw new IllegalArgumentException(key + " must be a list.");
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            String value = String.valueOf(item).trim().toUpperCase(Locale.ROOT);
            if (!allowed.contains(value)) throw new IllegalArgumentException("Unsupported value for " + key + ": " + value);
            if (!result.contains(value)) result.add(value);
        }
        return result;
    }

    private List<String> idList(Map<String, Object> src, String key) {
        Object raw = src.get(key);
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> list)) throw new IllegalArgumentException(key + " must be a list.");
        List<String> result = new ArrayList<>();
        for (Object item : list) result.add(text(item, 60, true));
        return result;
    }

    private String enumValue(Map<String, Object> src, String key, String fallback) {
        Object raw = src.get(key);
        if (raw == null) return fallback;
        String value = String.valueOf(raw).trim().toUpperCase(Locale.ROOT);
        if (!ENUMS.get(key).contains(value)) {
            throw new IllegalArgumentException("Unsupported " + key + ": " + value);
        }
        return value;
    }

    private String enumString(Object raw, List<String> allowed, String field) {
        if (raw == null) throw new IllegalArgumentException(field + " is required.");
        String value = String.valueOf(raw).trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(value)) throw new IllegalArgumentException("Unsupported " + field + ": " + value);
        return value;
    }

    private String colour(Map<String, Object> src, String key, String fallback) {
        Object raw = src.get(key);
        if (raw == null) return fallback;
        String value = String.valueOf(raw).trim();
        if (!value.matches("^#[0-9A-Fa-f]{6}$")) {
            throw new IllegalArgumentException(key + " must be a 6-digit hex colour.");
        }
        return value;
    }

    private boolean bool(Map<String, Object> src, String key, boolean fallback) {
        Object raw = src.get(key);
        return raw == null ? fallback : Boolean.parseBoolean(String.valueOf(raw));
    }

    private double number(Object raw, String field) {
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " must be a number.");
        }
    }

    private Map<String, Object> map(Object value, String field) {
        if (value == null) return new LinkedHashMap<>();
        if (!(value instanceof Map<?, ?> source)) throw new IllegalArgumentException(field + " must be an object.");
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            out.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return out;
    }

    /** Plain text only. Rejects markup so custom content cannot inject HTML, CSS or scripts. */
    private String text(Object value, int maxLength, boolean required) {
        if (value == null) {
            if (required) throw new IllegalArgumentException("A text value is required.");
            return null;
        }
        String text = String.valueOf(value)
                .chars()
                .filter(c -> c == '\n' || c == '\t' || c >= 0x20)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString()
                .trim();
        if (text.contains("<") || text.contains(">")) {
            throw new IllegalArgumentException("Markup is not allowed in report-card text.");
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException("Text exceeds the maximum length of " + maxLength + " characters.");
        }
        if (required && text.isEmpty()) throw new IllegalArgumentException("A text value is required.");
        return text;
    }
}
