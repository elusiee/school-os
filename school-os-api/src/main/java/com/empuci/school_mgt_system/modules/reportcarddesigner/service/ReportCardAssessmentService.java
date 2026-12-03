package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.*;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** School-scoped trait categories, traits, rating scales and student assessment values. */
@Service
@RequiredArgsConstructor
public class ReportCardAssessmentService {
    private final RcTraitCategoryRepository categories;
    private final RcTraitRepository traits;
    private final RcRatingScaleRepository scales;
    private final RcTraitScoreRepository scores;
    private final ReportCardDataEntryGuard entryGuard;
    private final UserRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<RcDtos.TraitCategory> categories(UUID orgId) {
        return categories.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).stream()
                .map(c -> {
                    List<RcDtos.Trait> list = traits.findByCategoryIdAndOrganizationIdOrderBySequenceAscNameAsc(c.getId(), orgId)
                            .stream().map(this::trait).toList();
                    return new RcDtos.TraitCategory(c.getId(), c.getName(), c.getKind(), c.getDescription(),
                            c.getSequence(), c.isActive(), list);
                }).toList();
    }

    @Transactional
    public RcDtos.TraitCategory createCategory(UUID orgId, UUID userId, RcDtos.CategoryRequest request) {
        String kind = normalise(request.kind(), List.of("AFFECTIVE", "PSYCHOMOTOR", "CUSTOM"), "kind");
        String name = text(request.name(), 100, "name");
        if (categories.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).stream()
                .anyMatch(c -> c.getName().equalsIgnoreCase(name))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A category with this name already exists.");
        }
        RcTraitCategory category = RcTraitCategory.builder()
                .organizationId(orgId).name(name).kind(kind).description(optionalText(request.description(), 300, "description"))
                .sequence(request.sequence()).active(request.active()).build();
        category = categories.save(category);
        audit(orgId, userId, "REPORT_CARD_TRAIT_CATEGORY_CREATED", category.getId(), name);
        return new RcDtos.TraitCategory(category.getId(), category.getName(), category.getKind(),
                category.getDescription(), category.getSequence(), category.isActive(), List.of());
    }

    @Transactional
    public RcDtos.TraitCategory updateCategory(UUID orgId, UUID userId, UUID id, RcDtos.CategoryRequest request) {
        RcTraitCategory category = ownedCategory(orgId, id);
        category.setName(text(request.name(), 100, "name"));
        category.setKind(normalise(request.kind(), List.of("AFFECTIVE", "PSYCHOMOTOR", "CUSTOM"), "kind"));
        category.setDescription(optionalText(request.description(), 300, "description"));
        category.setSequence(request.sequence());
        category.setActive(request.active());
        categories.save(category);
        audit(orgId, userId, "REPORT_CARD_TRAIT_CATEGORY_UPDATED", id, category.getName());
        return categories(orgId).stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public void deleteCategory(UUID orgId, UUID userId, UUID id) {
        RcTraitCategory category = ownedCategory(orgId, id);
        if (traits.existsByCategoryId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Remove or move the traits in this category first.");
        }
        categories.delete(category);
        audit(orgId, userId, "REPORT_CARD_TRAIT_CATEGORY_DELETED", id, category.getName());
    }

    @Transactional
    public RcDtos.Trait createTrait(UUID orgId, UUID userId, UUID categoryId, RcDtos.TraitRequest request) {
        RcTraitCategory category = ownedCategory(orgId, categoryId);
        String name = text(request.name(), 100, "name");
        RcTrait trait = RcTrait.builder()
                .organizationId(orgId).categoryId(category.getId()).name(name).sequence(request.sequence())
                .applicableLevels(request.applicableLevels() == null ? List.of() : request.applicableLevels().stream()
                        .map(v -> text(v, 40, "applicableLevel")).toList())
                .active(request.active()).build();
        trait = traits.save(trait);
        audit(orgId, userId, "REPORT_CARD_TRAIT_CREATED", trait.getId(), name);
        return trait(trait);
    }

    @Transactional
    public RcDtos.Trait updateTrait(UUID orgId, UUID userId, UUID id, RcDtos.TraitRequest request) {
        RcTrait trait = ownedTrait(orgId, id);
        trait.setName(text(request.name(), 100, "name"));
        trait.setSequence(request.sequence());
        trait.setApplicableLevels(request.applicableLevels() == null ? List.of() : request.applicableLevels().stream()
                .map(v -> text(v, 40, "applicableLevel")).toList());
        trait.setActive(request.active());
        traits.save(trait);
        audit(orgId, userId, "REPORT_CARD_TRAIT_UPDATED", id, trait.getName());
        return trait(trait);
    }

    @Transactional(readOnly = true)
    public List<RcDtos.Trait> traits(UUID orgId) {
        return traits.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).stream().map(this::trait).toList();
    }

    @Transactional(readOnly = true)
    public List<RcDtos.RatingScale> scales(UUID orgId) {
        return scales.findByOrganizationIdAndActiveTrueOrderByVersionNumberDesc(orgId).stream().map(this::scale).toList();
    }

    /**
     * Saving a scale with a name that already exists creates a NEW version. Existing scores keep the
     * scale id they were recorded with, so historical interpretation never changes silently.
     */
    @Transactional
    public RcDtos.RatingScale saveScale(UUID orgId, UUID userId, RcDtos.ScaleRequest request) {
        String name = text(request.name(), 100, "name");
        List<Map<String, Object>> values = validateValues(request.values());
        int nextVersion = scales.findByOrganizationIdAndNameOrderByVersionNumberDesc(orgId, name)
                .map(s -> s.getVersionNumber() + 1).orElse(1);
        RcRatingScale scale = RcRatingScale.builder()
                .organizationId(orgId).name(name).description(optionalText(request.description(), 300, "description"))
                .kind(normalise(request.kind(), List.of("NUMERIC", "LETTER", "DESCRIPTIVE"), "kind"))
                .versionNumber(nextVersion).values(values).active(request.active()).createdBy(userId).build();
        scale = scales.save(scale);
        audit(orgId, userId, "REPORT_CARD_RATING_SCALE_VERSION_CREATED", scale.getId(), name + " v" + nextVersion);
        return scale(scale);
    }

    @Transactional
    public RcDtos.RatingScale setScaleActive(UUID orgId, UUID userId, UUID id, boolean active) {
        RcRatingScale scale = ownedScale(orgId, id);
        scale.setActive(active);
        scales.save(scale);
        audit(orgId, userId, active ? "REPORT_CARD_RATING_SCALE_ACTIVATED" : "REPORT_CARD_RATING_SCALE_DEACTIVATED",
                id, scale.getName() + " v" + scale.getVersionNumber());
        return scale(scale);
    }

    /** Class-level or student-level entry. One row per student/term/trait; previous values are updated in place. */
    @Transactional
    public List<RcDtos.TraitScore> saveScores(UUID orgId, UUID userId, UUID studentId, UUID termId,
                                              RcDtos.TraitScoresRequest request) {
        if (request.scores() == null || request.scores().isEmpty()) return List.of();
        entryGuard.require(orgId, studentId, termId, "REPORT_CARD_CUSTOM_DATA_ENTRY");
        for (RcDtos.ScoreEntry entry : request.scores()) {
            RcTrait trait = ownedTrait(orgId, entry.traitId());
            RcRatingScale scale = ownedScale(orgId, entry.scaleId());
            String value = text(entry.ratingValue(), 40, "ratingValue");
            if (scale.getValues().stream().noneMatch(v -> value.equalsIgnoreCase(String.valueOf(v.get("value"))))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Rating value is not part of the selected scale for " + trait.getName() + ".");
            }
            RcTraitScore current = scores.findByStudentProfileIdAndTermIdAndTraitIdAndOrganizationId(
                    studentId, termId, trait.getId(), orgId).orElse(null);
            if (current == null) {
                current = RcTraitScore.builder().organizationId(orgId).studentProfileId(studentId).termId(termId)
                        .traitId(trait.getId()).recordedBy(userId).build();
            }
            current.setScaleId(scale.getId());
            current.setRatingValue(value);
            current.setRemark(text(entry.remark(), 500, "remark"));
            scores.save(current);
        }
        audit(orgId, userId, "REPORT_CARD_TRAIT_SCORES_SAVED", studentId, "term=" + termId);
        return scores(orgId, studentId, termId);
    }

    @Transactional(readOnly = true)
    public List<RcDtos.TraitScore> scores(UUID orgId, UUID studentId, UUID termId) {
        Map<UUID, RcTrait> traitMap = new HashMap<>();
        traits.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).forEach(t -> traitMap.put(t.getId(), t));
        Map<UUID, RcRatingScale> scaleMap = new HashMap<>();
        scales.findByOrganizationIdAndActiveTrueOrderByVersionNumberDesc(orgId).forEach(s -> scaleMap.put(s.getId(), s));
        List<RcDtos.TraitScore> out = new ArrayList<>();
        for (RcTraitScore score : scores.findByStudentProfileIdAndTermIdAndOrganizationId(studentId, termId, orgId)) {
            RcTrait trait = traitMap.get(score.getTraitId());
            if (trait == null) continue;
            RcTraitCategory category = categories.findByIdAndOrganizationId(trait.getCategoryId(), orgId).orElse(null);
            RcRatingScale scale = scaleMap.get(score.getScaleId());
            String label = scale == null ? null : scale.getValues().stream()
                    .filter(v -> String.valueOf(v.get("value")).equalsIgnoreCase(score.getRatingValue()))
                    .map(v -> String.valueOf(v.getOrDefault("label", v.getOrDefault("description", ""))))
                    .findFirst().orElse(null);
            out.add(new RcDtos.TraitScore(trait.getId(), trait.getName(), category == null ? null : category.getKind(),
                    score.getScaleId(), score.getRatingValue(), label, score.getRemark()));
        }
        return out;
    }

    public List<Map<String, Object>> assessmentSections(UUID orgId, UUID studentId, UUID termId) {
        List<RcDtos.TraitScore> saved = scores(orgId, studentId, termId);
        Map<UUID, RcDtos.TraitScore> byTrait = new HashMap<>();
        saved.forEach(s -> byTrait.put(s.traitId(), s));
        List<Map<String, Object>> out = new ArrayList<>();
        for (RcDtos.TraitCategory category : categories(orgId)) {
            List<Map<String, Object>> traitRows = new ArrayList<>();
            for (RcDtos.Trait trait : category.traits()) {
                RcDtos.TraitScore score = byTrait.get(trait.id());
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", trait.id());
                row.put("name", trait.name());
                row.put("rating", score == null ? null : score.ratingValue());
                row.put("label", score == null ? null : score.ratingLabel());
                row.put("remark", score == null ? null : score.remark());
                traitRows.add(row);
            }
            out.add(Map.of("id", category.id(), "name", category.name(), "kind", category.kind(), "traits", traitRows));
        }
        return out;
    }

    private List<Map<String, Object>> validateValues(List<Map<String, Object>> values) {
        if (values == null || values.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rating scale needs at least one value.");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int order = 0;
        for (Map<String, Object> raw : values) {
            if (raw == null || raw.get("value") == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every rating value needs a value.");
            }
            String value = text(raw.get("value"), 40, "rating value");
            if (!seen.add(value.toLowerCase(Locale.ROOT))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate rating value: " + value);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("value", value);
            item.put("label", optionalText(raw.get("label"), 100, "rating label"));
            item.put("description", optionalText(raw.get("description"), 300, "rating description"));
            item.put("order", raw.get("order") == null ? order++ : ((Number) raw.get("order")).intValue());
            out.add(item);
        }
        out.sort(Comparator.comparingInt(v -> (Integer) v.get("order")));
        return out;
    }

    private RcTraitCategory ownedCategory(UUID orgId, UUID id) {
        return categories.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trait category not found."));
    }

    private RcTrait ownedTrait(UUID orgId, UUID id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trait is required.");
        return traits.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trait not found."));
    }

    private RcRatingScale ownedScale(UUID orgId, UUID id) {
        if (id == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No active rating scale is configured.");
        return scales.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rating scale not found."));
    }

    private RcDtos.Trait trait(RcTrait t) {
        return new RcDtos.Trait(t.getId(), t.getCategoryId(), t.getName(), t.getSequence(), t.isActive(), t.getApplicableLevels());
    }

    private RcDtos.RatingScale scale(RcRatingScale s) {
        return new RcDtos.RatingScale(s.getId(), s.getName(), s.getDescription(), s.getKind(),
                s.getVersionNumber(), s.getValues(), s.isActive());
    }

    private String normalise(String value, List<String> allowed, String field) {
        if (value == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required.");
        String v = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(v)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported " + field + ".");
        return v;
    }

    private String optionalText(Object value, int max, String field) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        return text(value, max, field);
    }

    private String text(Object value, int max, String field) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required.");
        }
        String text = String.valueOf(value).trim();
        if (text.contains("<") || text.contains(">")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Markup is not allowed in " + field + ".");
        }
        if (text.length() > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is too long.");
        return text;
    }

    private void audit(UUID orgId, UUID userId, String action, UUID entityId, String details) {
        User actor = userId == null ? null : users.findByOrganizationIdAndId(orgId, userId).orElse(null);
        audit.record(actor, action, "REPORT_CARD_ASSESSMENT", entityId, details);
    }
}
