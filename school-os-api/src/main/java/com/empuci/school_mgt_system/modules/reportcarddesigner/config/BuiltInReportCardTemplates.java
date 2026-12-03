package com.empuci.school_mgt_system.modules.reportcarddesigner.config;

import com.empuci.school_mgt_system.modules.reportcarddesigner.validation.ReportCardConfigValidator;
import org.springframework.stereotype.Component;

import java.util.*;

/** Configurations for the built-in gallery. Templates differ by configuration, not by code paths. */
@Component
public class BuiltInReportCardTemplates {

    public record BuiltIn(String key, String name, String description, String baseKey) {}

    public static final String LEGACY = "LEGACY";
    public static final String MODERN = "MODERN";
    public static final String CLASSIC_NIGERIAN = "CLASSIC_NIGERIAN";
    public static final String NURSERY = "NURSERY_EARLY_YEARS";
    public static final String PRIMARY = "PRIMARY_HOLISTIC";
    public static final String SECONDARY = "SECONDARY_ACADEMIC";
    public static final String EDITORIAL_ACADEMIC = "EDITORIAL_ACADEMIC";
    public static final String NIGERIAN_CLASSIC = "NIGERIAN_CLASSIC";
    public static final String EARLY_YEARS_LEARNING_STORY = "EARLY_YEARS_LEARNING_STORY";
    public static final String MINIMAL_EXECUTIVE = "MINIMAL_EXECUTIVE";
    public static final String PERFORMANCE_DASHBOARD = "PERFORMANCE_DASHBOARD";

    private static final List<BuiltIn> CATALOGUE = List.of(
            new BuiltIn(LEGACY, "School OS Classic (migrated)", "The original School OS report-card layout, preserved for existing schools.", null),
            new BuiltIn(MODERN, "School OS Modern", "Clean typography, strong hierarchy and a modern branded report card.", LEGACY),
            new BuiltIn(CLASSIC_NIGERIAN, "Classic Nigerian School Report", "Traditional subject table with CA and examination breakdown, assessments and remarks.", LEGACY),
            new BuiltIn(NURSERY, "Nursery & Early Years Development", "Development-oriented reporting with configurable skills and descriptive ratings.", null),
            new BuiltIn(PRIMARY, "Primary School Holistic Report", "Academic performance with affective, psychomotor and attendance information.", LEGACY),
            new BuiltIn(SECONDARY, "Secondary School Academic Report", "Subject-oriented academic reporting with configurable assessment columns.", LEGACY),
            new BuiltIn(EDITORIAL_ACADEMIC, "Editorial Academic", "Modern editorial layout with dark masthead, spacious academic table, separate summary band and teacher comments.", LEGACY),
            new BuiltIn(NIGERIAN_CLASSIC, "Nigerian Classic", "Formal terminal report with centred school identity, double-line frame, serif typography and dense ruled marks table.", LEGACY),
            new BuiltIn(EARLY_YEARS_LEARNING_STORY, "Early Years Learning Story", "Child-centred developmental report organised around learning domains with observation text and descriptive ratings.", null),
            new BuiltIn(MINIMAL_EXECUTIVE, "Minimal Executive", "Premium monochrome report with numbered sections, precise alignment and clean signature area.", LEGACY),
            new BuiltIn(PERFORMANCE_DASHBOARD, "Performance Dashboard", "Data-led report with prominent overall metric, key indicators and horizontal subject score bars.", LEGACY));

    private final ReportCardConfigValidator validator;

    public BuiltInReportCardTemplates(ReportCardConfigValidator validator) {
        this.validator = validator;
    }

    public List<BuiltIn> catalogue() {
        return CATALOGUE;
    }

    public Map<String, Object> config(String key) {
        Map<String, Object> c = new LinkedHashMap<>();
        switch (key) {
            case MODERN -> {
                c.put("primaryColor", "#123F3A");
                c.put("secondaryColor", "#5B6B78");
                c.put("accentColor", "#10B981");
                c.put("font", "INTER");
                c.put("headerStyle", "MINIMAL");
                c.put("tableStyle", "STRIPED");
                c.put("layoutPreset", "SPACIOUS");
                c.put("signatureLayout", "THREE_COLUMN");
            }
            case CLASSIC_NIGERIAN -> {
                c.put("primaryColor", "#1F3B2C");
                c.put("secondaryColor", "#6B5B3A");
                c.put("accentColor", "#8C6A2F");
                c.put("font", "SERIF");
                c.put("headerStyle", "CENTERED");
                c.put("tableStyle", "BORDERED");
                c.put("borderStyle", "STRONG");
                c.put("layoutPreset", "COMFORTABLE");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT", "CLASS_SIZE"));
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", true));
            }
            case NURSERY -> {
                c.put("primaryColor", "#C2410C");
                c.put("secondaryColor", "#9A3412");
                c.put("accentColor", "#F59E0B");
                c.put("font", "BRICOLAGE");
                c.put("fontSize", "LARGE");
                c.put("headerStyle", "CENTERED");
                c.put("layoutPreset", "SPACIOUS");
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "PHOTO", "CLASS", "GENDER", "DATE_OF_BIRTH", "AGE"));
                c.put("summaryFields", List.of("SUBJECT_COUNT"));
                c.put("academicResults", Map.of("showAssessments", false, "showTotal", false, "showGrade", false));
                c.put("gradingLegend", Map.of("enabled", false, "showRange", false, "showDescription", true));
                c.put("attendance", Map.of("enabled", true, "showDays", true, "showRate", false));
            }
            case PRIMARY -> {
                c.put("primaryColor", "#1D4ED8");
                c.put("secondaryColor", "#475569");
                c.put("accentColor", "#F59E0B");
                c.put("font", "INTER");
                c.put("layoutPreset", "COMFORTABLE");
                c.put("signatureLayout", "THREE_COLUMN");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT"));
            }
            case SECONDARY -> {
                c.put("primaryColor", "#0F766E");
                c.put("secondaryColor", "#334155");
                c.put("accentColor", "#2563EB");
                c.put("font", "INTER");
                c.put("headerStyle", "BANNER");
                c.put("tableStyle", "BORDERED");
                c.put("layoutPreset", "COMFORTABLE");
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", false, "showTeacher", true));
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT", "CLASS_SIZE", "GPA"));
            }
            case LEGACY -> {
                c.put("primaryColor", "#0B1F1C");
                c.put("secondaryColor", "#6B7280");
                c.put("accentColor", "#0E7490");
                c.put("font", "INTER");
                c.put("headerStyle", "BANNER");
                c.put("tableStyle", "STRIPED");
                c.put("layoutPreset", "COMFORTABLE");
            }
            case EDITORIAL_ACADEMIC -> {
                c.put("primaryColor", "#102A43");
                c.put("secondaryColor", "#475569");
                c.put("accentColor", "#14B8A6");
                c.put("font", "INTER");
                c.put("headerStyle", "MINIMAL");
                c.put("layoutPreset", "SPACIOUS");
                c.put("sectionSpacing", "SPACIOUS");
                c.put("tableStyle", "PLAIN");
                c.put("borderStyle", "NONE");
                c.put("dividerStyle", "SOLID");
                c.put("signatureLayout", "THREE_COLUMN");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT", "GPA"));
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", true, "showTeacher", false));
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "PHOTO", "CLASS", "SECTION", "GENDER", "DATE_OF_BIRTH", "SESSION", "TERM"));
                c.put("sections", List.of(
                        Map.of("key", "SCHOOL_HEADER", "enabled", true, "order", 0, "settings", Map.of()),
                        Map.of("key", "SESSION_TERM", "enabled", true, "order", 1, "settings", Map.of()),
                        Map.of("key", "STUDENT_PROFILE", "enabled", true, "order", 2, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_RESULTS", "enabled", true, "order", 3, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_SUMMARY", "enabled", true, "order", 4, "settings", Map.of()),
                        Map.of("key", "GRADING_LEGEND", "enabled", true, "order", 5, "settings", Map.of()),
                        Map.of("key", "ATTENDANCE", "enabled", true, "order", 6, "settings", Map.of()),
                        Map.of("key", "TEACHER_REMARKS", "enabled", true, "order", 7, "settings", Map.of()),
                        Map.of("key", "PRINCIPAL_REMARKS", "enabled", true, "order", 8, "settings", Map.of()),
                        Map.of("key", "SIGNATURES", "enabled", true, "order", 9, "settings", Map.of()),
                        Map.of("key", "STAMP", "enabled", true, "order", 10, "settings", Map.of()),
                        Map.of("key", "FOOTER", "enabled", true, "order", 11, "settings", Map.of())
                ));
            }
            case NIGERIAN_CLASSIC -> {
                c.put("primaryColor", "#7C2D12");
                c.put("secondaryColor", "#D6A34A");
                c.put("accentColor", "#FEF3C7");
                c.put("font", "SERIF");
                c.put("fontSize", "NORMAL");
                c.put("headerStyle", "CENTERED");
                c.put("layoutPreset", "COMFORTABLE");
                c.put("tableStyle", "BORDERED");
                c.put("borderStyle", "STRONG");
                c.put("dividerStyle", "SOLID");
                c.put("signatureLayout", "STACKED");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "CLASS_SIZE", "SUBJECT_COUNT"));
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", true, "showTeacher", true));
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "CLASS", "SESSION", "TERM"));
                c.put("attendance", Map.of("enabled", true, "showDays", true, "showRate", false));
                c.put("sections", List.of(
                        Map.of("key", "SCHOOL_HEADER", "enabled", true, "order", 0, "settings", Map.of()),
                        Map.of("key", "SESSION_TERM", "enabled", true, "order", 1, "settings", Map.of()),
                        Map.of("key", "STUDENT_PROFILE", "enabled", true, "order", 2, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_RESULTS", "enabled", true, "order", 3, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_SUMMARY", "enabled", true, "order", 4, "settings", Map.of()),
                        Map.of("key", "GRADING_LEGEND", "enabled", true, "order", 5, "settings", Map.of()),
                        Map.of("key", "ATTENDANCE", "enabled", true, "order", 6, "settings", Map.of()),
                        Map.of("key", "TEACHER_REMARKS", "enabled", true, "order", 7, "settings", Map.of()),
                        Map.of("key", "PRINCIPAL_REMARKS", "enabled", true, "order", 8, "settings", Map.of()),
                        Map.of("key", "SIGNATURES", "enabled", true, "order", 9, "settings", Map.of()),
                        Map.of("key", "STAMP", "enabled", true, "order", 10, "settings", Map.of()),
                        Map.of("key", "NEXT_TERM", "enabled", true, "order", 11, "settings", Map.of()),
                        Map.of("key", "FOOTER", "enabled", true, "order", 12, "settings", Map.of())
                ));
            }
            case EARLY_YEARS_LEARNING_STORY -> {
                c.put("primaryColor", "#7C3AED");
                c.put("secondaryColor", "#A855F7");
                c.put("accentColor", "#F59E0B");
                c.put("font", "BRICOLAGE");
                c.put("fontSize", "LARGE");
                c.put("headerStyle", "CENTERED");
                c.put("layoutPreset", "SPACIOUS");
                c.put("sectionSpacing", "SPACIOUS");
                c.put("tableStyle", "PLAIN");
                c.put("borderStyle", "NONE");
                c.put("dividerStyle", "NONE");
                c.put("signatureLayout", "TWO_COLUMN");
                c.put("summaryFields", List.of("SUBJECT_COUNT"));
                c.put("academicResults", Map.of("showAssessments", false, "showTotal", false, "showGrade", false, "showRemark", false, "showTeacher", false));
                c.put("gradingLegend", Map.of("enabled", true, "showRange", false, "showDescription", true, "note", "Descriptive ratings based on observations"));
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "PHOTO", "CLASS", "GENDER", "DATE_OF_BIRTH", "AGE", "SESSION", "TERM"));
                c.put("attendance", Map.of("enabled", true, "showDays", true, "showRate", false));
                c.put("sections", List.of(
                        Map.of("key", "SCHOOL_HEADER", "enabled", true, "order", 0, "settings", Map.of()),
                        Map.of("key", "SESSION_TERM", "enabled", true, "order", 1, "settings", Map.of()),
                        Map.of("key", "STUDENT_PROFILE", "enabled", true, "order", 2, "settings", Map.of()),
                        Map.of("key", "AFFECTIVE_ASSESSMENT", "enabled", true, "order", 3, "settings", Map.of()),
                        Map.of("key", "PSYCHOMOTOR_ASSESSMENT", "enabled", true, "order", 4, "settings", Map.of()),
                        Map.of("key", "TEACHER_REMARKS", "enabled", true, "order", 5, "settings", Map.of()),
                        Map.of("key", "PRINCIPAL_REMARKS", "enabled", true, "order", 6, "settings", Map.of()),
                        Map.of("key", "ATTENDANCE", "enabled", true, "order", 7, "settings", Map.of()),
                        Map.of("key", "SIGNATURES", "enabled", true, "order", 8, "settings", Map.of()),
                        Map.of("key", "STAMP", "enabled", true, "order", 9, "settings", Map.of()),
                        Map.of("key", "FOOTER", "enabled", true, "order", 10, "settings", Map.of())
                ));
            }
            case MINIMAL_EXECUTIVE -> {
                c.put("primaryColor", "#111827");
                c.put("secondaryColor", "#6B7280");
                c.put("accentColor", "#374151");
                c.put("font", "INTER");
                c.put("fontSize", "SMALL");
                c.put("headerStyle", "MINIMAL");
                c.put("layoutPreset", "COMPACT");
                c.put("sectionSpacing", "NORMAL");
                c.put("tableStyle", "PLAIN");
                c.put("borderStyle", "NONE");
                c.put("dividerStyle", "NONE");
                c.put("signatureLayout", "TWO_COLUMN");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT"));
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", false, "showTeacher", false));
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "CLASS", "SESSION", "TERM"));
                c.put("attendance", Map.of("enabled", true, "showDays", true, "showRate", true));
                c.put("sections", List.of(
                        Map.of("key", "SCHOOL_HEADER", "enabled", true, "order", 0, "settings", Map.of()),
                        Map.of("key", "SESSION_TERM", "enabled", true, "order", 1, "settings", Map.of()),
                        Map.of("key", "STUDENT_PROFILE", "enabled", true, "order", 2, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_RESULTS", "enabled", true, "order", 3, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_SUMMARY", "enabled", true, "order", 4, "settings", Map.of()),
                        Map.of("key", "GRADING_LEGEND", "enabled", true, "order", 5, "settings", Map.of()),
                        Map.of("key", "ATTENDANCE", "enabled", true, "order", 6, "settings", Map.of()),
                        Map.of("key", "TEACHER_REMARKS", "enabled", true, "order", 7, "settings", Map.of()),
                        Map.of("key", "SIGNATURES", "enabled", true, "order", 8, "settings", Map.of()),
                        Map.of("key", "FOOTER", "enabled", true, "order", 9, "settings", Map.of())
                ));
            }
            case PERFORMANCE_DASHBOARD -> {
                c.put("primaryColor", "#0F172A");
                c.put("secondaryColor", "#475569");
                c.put("accentColor", "#34D399");
                c.put("font", "INTER");
                c.put("headerStyle", "BANNER");
                c.put("layoutPreset", "COMFORTABLE");
                c.put("tableStyle", "PLAIN");
                c.put("borderStyle", "LIGHT");
                c.put("dividerStyle", "SOLID");
                c.put("signatureLayout", "THREE_COLUMN");
                c.put("summaryFields", List.of("TOTAL", "AVERAGE", "POSITION", "SUBJECT_COUNT", "CLASS_SIZE", "GPA", "PERCENTAGE"));
                c.put("academicResults", Map.of("showAssessments", true, "showTotal", true, "showGrade", true, "showRemark", true, "showTeacher", true));
                c.put("studentFields", List.of("NAME", "ADMISSION_NUMBER", "PHOTO", "CLASS", "SECTION", "GENDER", "DATE_OF_BIRTH", "SESSION", "TERM"));
                c.put("attendance", Map.of("enabled", true, "showDays", true, "showRate", true));
                c.put("sections", List.of(
                        Map.of("key", "SCHOOL_HEADER", "enabled", true, "order", 0, "settings", Map.of()),
                        Map.of("key", "SESSION_TERM", "enabled", true, "order", 1, "settings", Map.of()),
                        Map.of("key", "STUDENT_PROFILE", "enabled", true, "order", 2, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_RESULTS", "enabled", true, "order", 3, "settings", Map.of()),
                        Map.of("key", "ACADEMIC_SUMMARY", "enabled", true, "order", 4, "settings", Map.of()),
                        Map.of("key", "GRADING_LEGEND", "enabled", true, "order", 5, "settings", Map.of()),
                        Map.of("key", "ATTENDANCE", "enabled", true, "order", 6, "settings", Map.of()),
                        Map.of("key", "AFFECTIVE_ASSESSMENT", "enabled", true, "order", 7, "settings", Map.of()),
                        Map.of("key", "PSYCHOMOTOR_ASSESSMENT", "enabled", true, "order", 8, "settings", Map.of()),
                        Map.of("key", "TEACHER_REMARKS", "enabled", true, "order", 9, "settings", Map.of()),
                        Map.of("key", "PRINCIPAL_REMARKS", "enabled", true, "order", 10, "settings", Map.of()),
                        Map.of("key", "SIGNATURES", "enabled", true, "order", 11, "settings", Map.of()),
                        Map.of("key", "STAMP", "enabled", true, "order", 12, "settings", Map.of()),
                        Map.of("key", "FOOTER", "enabled", true, "order", 13, "settings", Map.of())
                ));
            }
            default -> throw new IllegalArgumentException("Unknown built-in template: " + key);
        }
        return validator.validate(c);
    }
}
