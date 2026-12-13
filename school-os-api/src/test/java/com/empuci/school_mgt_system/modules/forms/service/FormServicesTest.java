package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FieldReorderRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormCreateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.FormUpdateRequest;
import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.SubmissionResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import com.empuci.school_mgt_system.modules.forms.entity.FormTargetRole;
import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormFieldRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormRepository;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormSubmissionRepository;
import com.empuci.school_mgt_system.modules.forms.repository.FormTargetRoleRepository;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Service-level tests with in-memory repositories (JDK proxies, so no database and no Spring context).
 * They focus on what matters for safety: school isolation, lifecycle rules, and that only
 * validated, allow-listed data is ever stored.
 */
class FormServicesTest {

    private final UUID orgA = UUID.randomUUID();
    private final UUID orgB = UUID.randomUUID();
    private final UUID userA = UUID.randomUUID();

    private final Map<UUID, CustomForm> forms = new LinkedHashMap<>();
    private final Map<UUID, CustomFormField> fields = new LinkedHashMap<>();
    private final Map<UUID, CustomFormSubmission> submissions = new LinkedHashMap<>();
    private final Map<UUID, FormTargetRole> targetRoles = new LinkedHashMap<>();
    private final Map<UUID, Role> roles = new LinkedHashMap<>();
    private final List<UserRoleAssignment> assignments = new ArrayList<>();

    private final CustomFormRepository formRepository = fake(CustomFormRepository.class, this::formCall);
    private final CustomFormFieldRepository fieldRepository = fake(CustomFormFieldRepository.class, this::fieldCall);
    private final CustomFormSubmissionRepository submissionRepository =
            fake(CustomFormSubmissionRepository.class, this::submissionCall);
    private final FormTargetRoleRepository targetRoleRepository =
            fake(FormTargetRoleRepository.class, this::targetRoleCall);
    private final RoleRepository roleRepository = fake(RoleRepository.class, this::roleCall);
    private final UserRoleAssignmentRepository assignmentRepository =
            fake(UserRoleAssignmentRepository.class, this::assignmentCall);

    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);
    private final AuthorizationEvaluator evaluator = mock(AuthorizationEvaluator.class);
    private final AuditService auditService = mock(AuditService.class);
    private final UserRepository userRepository = mock(UserRepository.class);

    private final FormAudienceService audienceService = new FormAudienceService(
            roleRepository, targetRoleRepository, assignmentRepository);
    private final CustomFormService formService = new CustomFormService(
            formRepository, fieldRepository, securityHelper, audienceService, auditService, userRepository);
    private final CustomFieldService fieldService =
            new CustomFieldService(formRepository, fieldRepository, evaluator);
    private final FormSubmissionService submissionService = new FormSubmissionService(
            formRepository, fieldRepository, submissionRepository, securityHelper, evaluator, null, audienceService);

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    // ------------------------------------------------------------------ helpers

    private void as(UUID org) {
        as(org, userA);
    }

    private void as(UUID org, UUID userId) {
        TenantContext.setOrganizationId(org);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        ensureDefaultAssignment(org, userId);
    }

    private void ensureDefaultAssignment(UUID org, UUID userId) {
        boolean hasAny = assignments.stream()
                .anyMatch(a -> a.getUser().getId().equals(userId) && a.getOrganization().getId().equals(org));
        if (!hasAny) {
            Role defaultRole = roles.values().stream()
                    .filter(r -> r.getOrganization().getId().equals(org) && "DEFAULT_MEMBER".equals(r.getName()))
                    .findFirst()
                    .orElseGet(() -> createRole(org, "DEFAULT_MEMBER", true, true));
            grantRole(org, userId, defaultRole);
        }
    }

    private Role createRole(UUID orgId, String name, boolean systemRole, boolean active) {
        Organization o = Organization.builder().id(orgId).name("Org " + orgId).slug("org-" + orgId).build();
        Role role = Role.builder()
                .id(UUID.randomUUID())
                .organization(o)
                .name(name)
                .systemRole(systemRole)
                .active(active)
                .build();
        roles.put(role.getId(), role);
        return role;
    }

    private UserRoleAssignment grantRole(UUID orgId, UUID userId, Role role) {
        Organization o = Organization.builder().id(orgId).name("Org " + orgId).slug("org-" + orgId).build();
        User u = User.builder().id(userId).organization(o).email(userId + "@test.local").build();
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .id(UUID.randomUUID())
                .user(u)
                .organization(o)
                .role(role)
                .scopeType(ScopeType.ORGANIZATION)
                .build();
        assignments.add(assignment);
        return assignment;
    }

    private static FieldCreateRequest text(String key, boolean required) {
        return new FieldCreateRequest(key, "Label " + key, null, FieldType.TEXT, required, false, null,
                null, null, null, null, null, null);
    }

    private static FieldCreateRequest select(String key, String... options) {
        return new FieldCreateRequest(key, "Label " + key, null, FieldType.SELECT, false, false, null,
                null, null, null, null, null, List.of(options));
    }

    private static FieldCreateRequest sensitiveText(String key) {
        return new FieldCreateRequest(key, "Label " + key, null, FieldType.TEXT, false, true, null,
                null, null, null, null, null, null);
    }

    private FormResponse newPublishedForm(FieldCreateRequest... requests) {
        FormResponse form = formService.createForm(new FormCreateRequest("Parent survey", null, null, null, null, null));
        for (FieldCreateRequest r : requests) {
            formService.addField(form.id(), r);
        }
        return formService.publish(form.id());
    }

    private static ResponseStatusException notFound(Runnable call) {
        return assertThrows(ResponseStatusException.class, call::run);
    }

    // ------------------------------------------------------------------ school isolation

    @Test
    void anotherSchoolCannotSeeOrChangeAForm() {
        as(orgA);
        FormResponse form = newPublishedForm(text("hobby", false));
        FieldCreateRequest probe = text("extra", false);

        as(orgB);
        assertEquals(HttpStatus.NOT_FOUND, notFound(() -> formService.getForm(form.id())).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, notFound(() -> formService.getFormForFilling(form.id())).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, notFound(() -> formService.addField(form.id(), probe)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, notFound(() -> formService.close(form.id())).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, notFound(() -> formService.archive(form.id())).getStatusCode());
        assertTrue(formService.listStandaloneForms().isEmpty());
        assertTrue(formService.listAvailableForSubmission().isEmpty());
    }

    @Test
    void anotherSchoolCannotSubmitToAForm() {
        as(orgA);
        FormResponse form = newPublishedForm(text("hobby", false));

        as(orgB);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> submissionService.submit(form.id(), new SubmissionRequest(Map.of("hobby", "chess"))));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        assertTrue(submissions.isEmpty());
    }

    @Test
    void theSchoolComesOnlyFromTheTenantContext() {
        TenantContext.clear();
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> formService.listStandaloneForms()).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> fieldService.activeDefinitions(FormPurpose.USER_REGISTRATION)).getStatusCode());
    }

    @Test
    void eachSchoolHasItsOwnBuiltInFormAndFieldsNeverLeakAcross() {
        as(orgA);
        FormResponse builtInA = formService.getBuiltInForm(FormPurpose.USER_REGISTRATION);
        formService.addField(builtInA.id(), text("blood_group", true));

        as(orgB);
        FormResponse builtInB = formService.getBuiltInForm(FormPurpose.USER_REGISTRATION);
        assertFalse(builtInA.id().equals(builtInB.id()));
        assertTrue(builtInB.fields().isEmpty());
        // School B has no fields, so a payload naming school A's field is rejected as unknown.
        assertThrows(CustomFieldValidationException.class, () -> fieldService.validateForCreate(
                FormPurpose.USER_REGISTRATION, Map.of("blood_group", "O")));
        assertTrue(fieldService.validateForCreate(FormPurpose.USER_REGISTRATION, null).isEmpty());
    }

    // ------------------------------------------------------------------ definition lifecycle

    @Test
    void publishNeedsAnActiveFieldAndArchivedFormsAreFrozen() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Trip form", null, null, null, null, null));
        assertThrows(ConflictException.class, () -> formService.publish(form.id()));

        formService.addField(form.id(), text("name", true));
        assertEquals(FormStatus.PUBLISHED, formService.publish(form.id()).status());
        assertEquals(FormStatus.CLOSED, formService.close(form.id()).status());
        assertEquals(FormStatus.PUBLISHED, formService.publish(form.id()).status());

        formService.archive(form.id());
        assertThrows(ConflictException.class, () -> formService.addField(form.id(), text("late", false)));
        assertThrows(ConflictException.class, () -> formService.publish(form.id()));
    }

    @Test
    void builtInFormsCannotBePublishedButTheirFieldsCanBeManaged() {
        as(orgA);
        FormResponse builtIn = formService.getBuiltInForm(FormPurpose.STUDENT_ONBOARDING);
        assertThrows(ConflictException.class, () -> formService.publish(builtIn.id()));
        assertThrows(ConflictException.class, () -> formService.archive(builtIn.id()));
        FormResponse withField = formService.addField(builtIn.id(), text("allergies", false));
        assertEquals(1, withField.fields().size());
    }

    @Test
    void fieldKeysAreUniquePerFormAndMustBeWellFormed() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Survey", null, null, null, null, null));
        formService.addField(form.id(), text("hobby", false));
        assertThrows(ConflictException.class, () -> formService.addField(form.id(), text("hobby", false)));
        for (String bad : new String[]{"Hobby", "1hobby", "__proto__", "a-b", "a b"}) {
            assertThrows(CustomFieldValidationException.class, () -> formService.addField(form.id(), text(bad, false)), bad);
        }
    }

    @Test
    void schemaVersionIncreasesWhenFieldsChange() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Survey", null, null, null, null, null));
        int v0 = form.schemaVersion();
        FormResponse afterAdd = formService.addField(form.id(), text("hobby", false));
        assertTrue(afterAdd.schemaVersion() > v0);
        UUID fieldId = afterAdd.fields().get(0).id();
        FormResponse afterOff = formService.setFieldActive(form.id(), fieldId, false);
        assertTrue(afterOff.schemaVersion() > afterAdd.schemaVersion());
        assertFalse(afterOff.fields().get(0).active());
    }

    @Test
    void reorderingNeedsEveryFieldExactlyOnce() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Survey", null, null, null, null, null));
        formService.addField(form.id(), text("a", false));
        FormResponse two = formService.addField(form.id(), text("b", false));
        UUID a = two.fields().get(0).id();
        UUID b = two.fields().get(1).id();

        assertThrows(CustomFieldValidationException.class,
                () -> formService.reorderFields(form.id(), new FieldReorderRequest(List.of(a))));
        assertThrows(CustomFieldValidationException.class,
                () -> formService.reorderFields(form.id(), new FieldReorderRequest(List.of(a, a))));
        assertThrows(CustomFieldValidationException.class, () -> formService.reorderFields(form.id(),
                new FieldReorderRequest(List.of(a, UUID.randomUUID()))));
        FormResponse reordered = formService.reorderFields(form.id(), new FieldReorderRequest(List.of(b, a)));
        assertEquals(b, reordered.fields().get(0).id());
    }

    @Test
    void formTitlesAreSanitizedAndSlugsAreUniqueAndNeverReserved() {
        as(orgA);
        assertThrows(CustomFieldValidationException.class,
                () -> formService.createForm(new FormCreateRequest("<script>x</script>", null, null, null, null, null)));
        assertThrows(CustomFieldValidationException.class,
                () -> formService.createForm(new FormCreateRequest("   ", null, null, null, null, null)));
        assertThrows(CustomFieldValidationException.class, () -> formService.createForm(new FormCreateRequest(
                "Ok", null, Instant.parse("2030-01-02T00:00:00Z"), Instant.parse("2030-01-01T00:00:00Z"), null, null)));

        String first = formService.createForm(new FormCreateRequest("Sports Day!", null, null, null, null, null)).slug();
        String second = formService.createForm(new FormCreateRequest("Sports Day!", null, null, null, null, null)).slug();
        String reserved = formService.createForm(new FormCreateRequest("User Registration", null, null, null, null, null)).slug();
        assertEquals("sports-day", first);
        assertEquals("sports-day-2", second);
        assertEquals("user-registration-2", reserved);
    }

    @Test
    void errorsInInitialFieldsPointAtTheOffendingIndex() {
        as(orgA);
        CustomFieldValidationException e = assertThrows(CustomFieldValidationException.class,
                () -> formService.createForm(new FormCreateRequest("Survey", null, null, null, null,
                        List.of(text("ok", false), select("choice")))));
        assertTrue(e.getErrors().keySet().stream().anyMatch(k -> k.startsWith("fields[1].")));
    }

    // ------------------------------------------------------------------ custom-field hook

    @Test
    void hookRejectsUnknownKeysAndMissingRequiredFieldsAndKeepsOnlyCleanValues() {
        as(orgA);
        FormResponse builtIn = formService.getBuiltInForm(FormPurpose.STUDENT_ONBOARDING);
        formService.addField(builtIn.id(), text("blood_group", true));
        formService.addField(builtIn.id(), text("hobby", false));

        assertThrows(CustomFieldValidationException.class,
                () -> fieldService.validateForCreate(FormPurpose.STUDENT_ONBOARDING, Map.of("hobby", "chess")));
        Map<String, Object> hacked = new LinkedHashMap<>();
        hacked.put("blood_group", "O");
        hacked.put("isAdmin", true);
        assertThrows(CustomFieldValidationException.class,
                () -> fieldService.validateForCreate(FormPurpose.STUDENT_ONBOARDING, hacked));
        assertThrows(CustomFieldValidationException.class, () -> fieldService.validateForCreate(
                FormPurpose.STUDENT_ONBOARDING, Map.of("blood_group", "<img src=x onerror=alert(1)>")));

        Map<String, Object> stored = fieldService.validateForCreate(
                FormPurpose.STUDENT_ONBOARDING, Map.of("blood_group", "  O+ "));
        assertEquals(Map.of("blood_group", "O+"), stored);
    }

    @Test
    void hookUpdateMergesClearsAndIgnoresMissingRequiredFields() {
        as(orgA);
        FormResponse builtIn = formService.getBuiltInForm(FormPurpose.USER_REGISTRATION);
        formService.addField(builtIn.id(), text("dept", true));
        formService.addField(builtIn.id(), text("hobby", false));

        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("dept", "Maths");
        existing.put("hobby", "chess");
        Map<String, Object> clearHobby = new LinkedHashMap<>();
        clearHobby.put("hobby", null);

        assertEquals(Map.of("dept", "Maths"),
                fieldService.validateForUpdate(FormPurpose.USER_REGISTRATION, existing, clearHobby));
        assertEquals(existing, fieldService.validateForUpdate(FormPurpose.USER_REGISTRATION, existing, null));
        Map<String, Object> clearRequired = new LinkedHashMap<>();
        clearRequired.put("dept", null);
        assertThrows(CustomFieldValidationException.class,
                () -> fieldService.validateForUpdate(FormPurpose.USER_REGISTRATION, existing, clearRequired));
    }

    @Test
    void deactivatedFieldsAreRejectedOnInputAndHiddenOnOutput() {
        as(orgA);
        FormResponse builtIn = formService.getBuiltInForm(FormPurpose.USER_REGISTRATION);
        FormResponse withField = formService.addField(builtIn.id(), text("hobby", false));
        formService.setFieldActive(builtIn.id(), withField.fields().get(0).id(), false);

        assertThrows(CustomFieldValidationException.class, () -> fieldService.validateForCreate(
                FormPurpose.USER_REGISTRATION, Map.of("hobby", "chess")));
        assertTrue(fieldService.visibleTo(FormPurpose.USER_REGISTRATION, Map.of("hobby", "chess")).isEmpty());
    }

    @Test
    void sensitiveValuesAreHiddenWithoutThePermission() {
        as(orgA);
        FormResponse builtIn = formService.getBuiltInForm(FormPurpose.STUDENT_ONBOARDING);
        formService.addField(builtIn.id(), text("hobby", false));
        formService.addField(builtIn.id(), sensitiveText("medical_notes"));
        Map<String, Object> stored = new LinkedHashMap<>();
        stored.put("hobby", "chess");
        stored.put("medical_notes", "asthma");
        stored.put("ghost_key", "not in any definition");

        when(evaluator.hasPermission(any(), eq("FORM_SENSITIVE_VIEW"))).thenReturn(false);
        assertEquals(Map.of("hobby", "chess"), fieldService.visibleTo(FormPurpose.STUDENT_ONBOARDING, stored));

        when(evaluator.hasPermission(any(), eq("FORM_SENSITIVE_VIEW"))).thenReturn(true);
        Map<String, Object> visible = fieldService.visibleTo(FormPurpose.STUDENT_ONBOARDING, stored);
        assertEquals("asthma", visible.get("medical_notes"));
        assertFalse(visible.containsKey("ghost_key"));
    }

    // ------------------------------------------------------------------ submissions

    @Test
    void submissionStoresOnlyValidatedAnswersWithVersionBranchAndSubmitter() {
        as(orgA);
        UUID branch = UUID.randomUUID();
        BranchContext.setBranchId(branch);
        FormResponse form = newPublishedForm(text("name", true), select("size", "S", "M", "L"));

        SubmissionResponse ack = submissionService.submit(form.id(),
                new SubmissionRequest(Map.of("name", "  Ada ", "size", "M")));
        assertNull(ack.answers());
        CustomFormSubmission saved = submissions.get(ack.id());
        assertEquals(orgA, saved.getOrganizationId());
        assertEquals(userA, saved.getSubmittedBy());
        assertEquals(branch, saved.getBranchId());
        assertEquals(forms.get(form.id()).getSchemaVersion(), saved.getFormSchemaVersion());
        assertEquals("Ada", saved.getAnswers().get("name"));
        assertEquals("M", saved.getAnswers().get("size"));
    }

    @Test
    void submissionRejectsBadPayloadsAndStoresNothing() {
        as(orgA);
        FormResponse form = newPublishedForm(text("name", true), select("size", "S", "M"));
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("name", "Ada");
        extra.put("role", "admin");
        Map<String, Object> markup = Map.of("name", "<script>alert(1)</script>");
        Map<String, Object> badChoice = Map.of("name", "Ada", "size", "XXL");

        for (Map<String, Object> bad : List.of(Map.<String, Object>of(), extra, markup, badChoice)) {
            assertThrows(CustomFieldValidationException.class,
                    () -> submissionService.submit(form.id(), new SubmissionRequest(bad)));
        }
        assertThrows(CustomFieldValidationException.class,
                () -> submissionService.submit(form.id(), new SubmissionRequest(null)));
        assertTrue(submissions.isEmpty());
    }

    @Test
    void draftArchivedAndClosedFormsDoNotAcceptSubmissions() {
        as(orgA);
        FormResponse draft = formService.createForm(new FormCreateRequest("Draft", null, null, null, null, null));
        formService.addField(draft.id(), text("name", false));
        SubmissionRequest request = new SubmissionRequest(Map.of("name", "Ada"));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> submissionService.submit(draft.id(), request)).getStatusCode());

        FormResponse live = formService.publish(draft.id());
        submissionService.submit(live.id(), request);
        formService.close(live.id());
        assertThrows(ConflictException.class, () -> submissionService.submit(live.id(), request));

        formService.archive(live.id());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> submissionService.submit(live.id(), request)).getStatusCode());
    }

    @Test
    void formsOutsideTheirOpeningWindowAreClosed() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Timed", null,
                Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), null, List.of(text("name", false))));
        formService.publish(form.id());
        assertThrows(ConflictException.class,
                () -> submissionService.submit(form.id(), new SubmissionRequest(Map.of("name", "Ada"))));
        assertTrue(formService.listAvailableForSubmission().isEmpty());
    }

    @Test
    void oneResponsePerPersonWhenMultipleSubmissionsAreOff() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Poll", null, null, null, false,
                List.of(text("name", false))));
        formService.publish(form.id());
        SubmissionRequest request = new SubmissionRequest(Map.of("name", "Ada"));
        submissionService.submit(form.id(), request);
        assertThrows(ConflictException.class, () -> submissionService.submit(form.id(), request));
        assertEquals(1, submissions.size());
    }

    @Test
    void fillViewShowsOnlyActiveFieldsOfPublishedForms() {
        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest("Survey", null, null, null, null,
                List.of(text("a", false), text("b", false))));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> formService.getFormForFilling(form.id())).getStatusCode());
        FormResponse live = formService.publish(form.id());
        formService.setFieldActive(form.id(), live.fields().get(1).id(), false);
        assertEquals(1, formService.getFormForFilling(form.id()).fields().size());
        assertEquals(2, formService.getForm(form.id()).fields().size());
    }

    // ------------------------------------------------------------------ export guard

    @Test
    void spreadsheetFormulaStartersAreNeutralizedButNormalValuesAreNot() {
        for (String risky : new String[]{"=SUM(A1)", "@cmd", "+cmd|' /C calc'!A0", "-cmd", "\tTab", "\rCR"}) {
            assertTrue(FormSubmissionService.neutralize(risky).startsWith("'"), risky);
        }
        for (String safe : new String[]{"+234 803 123 4567", "-5", "-", "+", "Ada", "(0803) 123", "3.14", ""}) {
            assertEquals(safe, FormSubmissionService.neutralize(safe), safe);
        }
        assertEquals("", FormSubmissionService.neutralize(null));
    }

    // ------------------------------------------------------------------ access mode & audience targeting

    @Test
    void selectedAudienceRequiresAtLeastOneActiveRoleFromSameOrganization() {
        as(orgA);
        Role foreignRole = createRole(orgB, "FOREIGN_ROLE", false, true);
        Role inactiveRole = createRole(orgA, "RETIRED_ROLE", false, false);

        assertThrows(CustomFieldValidationException.class, () -> formService.createForm(
                new FormCreateRequest("Targeted", null, null, null, true, List.of(text("q", false)),
                        FormAccessMode.PRIVATE, FormAudienceMode.SELECTED, List.of())));
        assertThrows(CustomFieldValidationException.class, () -> formService.createForm(
                new FormCreateRequest("Foreign", null, null, null, true, List.of(text("q", false)),
                        FormAccessMode.PRIVATE, FormAudienceMode.SELECTED, List.of(foreignRole.getId()))));
        assertThrows(CustomFieldValidationException.class, () -> formService.createForm(
                new FormCreateRequest("Inactive", null, null, null, true, List.of(text("q", false)),
                        FormAccessMode.PRIVATE, FormAudienceMode.SELECTED, List.of(inactiveRole.getId()))));
    }

    @Test
    void privateSelectedAudienceEnforcesRolesImmediatelyAndRespectsCustomRoles() {
        Role teacherRole = createRole(orgA, "TEACHER", true, true);
        Role customRole = createRole(orgA, "PTA_CHAIR", false, true);
        Role parentRole = createRole(orgA, "PARENT", true, true);

        UUID creatorId = UUID.randomUUID();
        UUID teacherUser = UUID.randomUUID();
        UUID customRoleUser = UUID.randomUUID();
        UUID parentUser = UUID.randomUUID();

        as(orgA, creatorId);
        FormResponse form = formService.createForm(new FormCreateRequest(
                "Staff & PTA Poll", null, null, null, true, List.of(text("note", true)),
                FormAccessMode.PRIVATE, FormAudienceMode.SELECTED, List.of(teacherRole.getId(), customRole.getId())));
        formService.publish(form.id());

        assertEquals(FormAccessMode.PRIVATE, form.accessMode());
        assertEquals(FormAudienceMode.SELECTED, form.audienceMode());
        assertEquals(2, form.targetRoles().size());

        UserRoleAssignment teacherAssignment = grantRole(orgA, teacherUser, teacherRole);
        grantRole(orgA, customRoleUser, customRole);
        grantRole(orgA, parentUser, parentRole);

        // Teacher qualifies
        as(orgA, teacherUser);
        assertEquals(1, formService.listAvailableForSubmission().size());
        assertEquals(form.id(), formService.getFormForFilling(form.id()).id());
        assertNotNull(submissionService.submit(form.id(), new SubmissionRequest(Map.of("note", "teacher ok"))).id());

        // Custom role qualifies
        as(orgA, customRoleUser);
        assertEquals(1, formService.listAvailableForSubmission().size());
        assertNotNull(submissionService.submit(form.id(), new SubmissionRequest(Map.of("note", "custom ok"))).id());

        // Non-targeted role (parent) is denied without leaking existence
        as(orgA, parentUser);
        assertTrue(formService.listAvailableForSubmission().isEmpty());
        assertEquals(HttpStatus.NOT_FOUND,
                notFound(() -> formService.getFormForFilling(form.id())).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                notFound(() -> submissionService.submit(form.id(), new SubmissionRequest(Map.of("note", "bypass")))).getStatusCode());

        // Removing teacher's role revokes access immediately without republishing
        assignments.remove(teacherAssignment);
        as(orgA, teacherUser);
        assertTrue(formService.listAvailableForSubmission().isEmpty());
        assertEquals(HttpStatus.NOT_FOUND,
                notFound(() -> formService.getFormForFilling(form.id())).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                notFound(() -> submissionService.submit(form.id(), new SubmissionRequest(Map.of("note", "after revoke")))).getStatusCode());
    }

    @Test
    void publicFormWithSelectedRolesAllowsAnyAuthenticatedRespondentAndSwitchingToAllClearsRoles() {
        Role teacherRole = createRole(orgA, "TEACHER", true, true);
        Role parentRole = createRole(orgA, "PARENT", true, true);
        UUID parentUser = UUID.randomUUID();
        grantRole(orgA, parentUser, parentRole);

        as(orgA);
        FormResponse form = formService.createForm(new FormCreateRequest(
                "Open Event", null, null, null, true, List.of(text("rsvp", true)),
                FormAccessMode.PUBLIC, FormAudienceMode.SELECTED, List.of(teacherRole.getId())));
        formService.publish(form.id());

        // Public bypasses role targeting even for authenticated non-target users
        as(orgA, parentUser);
        assertEquals(1, formService.listAvailableForSubmission().size());
        assertEquals(form.id(), formService.getFormForFilling(form.id()).id());
        assertNotNull(submissionService.submit(form.id(), new SubmissionRequest(Map.of("rsvp", "yes"))).id());

        // Updating to PRIVATE + ALL clears targetRoles and triggers access audit
        as(orgA);
        FormResponse updated = formService.updateForm(form.id(), new FormUpdateRequest(
                "Open Event", null, null, null, true,
                FormAccessMode.PRIVATE, FormAudienceMode.ALL, List.of()));
        assertEquals(FormAccessMode.PRIVATE, updated.accessMode());
        assertEquals(FormAudienceMode.ALL, updated.audienceMode());
        assertTrue(updated.targetRoles().isEmpty());
        org.mockito.Mockito.verify(auditService).recordSystemEvent(
                any(), eq("UPDATE_ACCESS"), eq("CUSTOM_FORM"), eq(form.id()), any());
    }

    // ------------------------------------------------------------------ in-memory repositories

    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private Object formCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "save": {
                CustomForm f = (CustomForm) a[0];
                if (f.getId() == null) {
                    f.setId(UUID.randomUUID());
                }
                forms.put(f.getId(), f);
                return f;
            }
            case "findByIdAndOrganizationId":
                return Optional.ofNullable(forms.get(a[0])).filter(f -> f.getOrganizationId().equals(a[1]));
            case "findByOrganizationIdAndPurpose":
                return forms.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getPurpose() == a[1]).findFirst();
            case "existsByOrganizationIdAndSlug":
                return forms.values().stream()
                        .anyMatch(f -> f.getOrganizationId().equals(a[0]) && f.getSlug().equals(a[1]));
            case "countByOrganizationIdAndPurpose":
                return forms.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getPurpose() == a[1]).count();
            case "findByOrganizationIdAndPurposeOrderByCreatedAtDesc":
                return forms.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getPurpose() == a[1])
                        .collect(Collectors.toList());
            case "findByOrganizationIdAndPurposeAndStatusOrderByTitleAsc":
                return forms.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getPurpose() == a[1] && f.getStatus() == a[2])
                        .collect(Collectors.toList());
            case "insertBuiltInIfAbsent": {
                UUID org = (UUID) a[0];
                FormPurpose purpose = FormPurpose.valueOf((String) a[1]);
                boolean exists = forms.values().stream()
                        .anyMatch(f -> f.getOrganizationId().equals(org) && f.getPurpose() == purpose);
                if (exists) {
                    return 0;
                }
                CustomForm f = new CustomForm();
                f.setId(UUID.randomUUID());
                f.setOrganizationId(org);
                f.setPurpose(purpose);
                f.setSlug((String) a[2]);
                f.setTitle((String) a[3]);
                f.setStatus(FormStatus.PUBLISHED);
                forms.put(f.getId(), f);
                return 1;
            }
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    private Object fieldCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "save": {
                CustomFormField f = (CustomFormField) a[0];
                if (f.getId() == null) {
                    f.setId(UUID.randomUUID());
                }
                fields.put(f.getId(), f);
                return f;
            }
            case "saveAll": {
                List<Object> out = new ArrayList<>();
                for (Object o : (Iterable<?>) a[0]) {
                    CustomFormField f = (CustomFormField) o;
                    fields.put(f.getId(), f);
                    out.add(f);
                }
                return out;
            }
            case "findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc":
                return fields.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getFormId().equals(a[1]))
                        .sorted((x, y) -> Integer.compare(x.getSortOrder(), y.getSortOrder()))
                        .collect(Collectors.toList());
            case "findByIdAndOrganizationIdAndFormId":
                return Optional.ofNullable(fields.get(a[0]))
                        .filter(f -> f.getOrganizationId().equals(a[1]) && f.getFormId().equals(a[2]));
            case "existsByOrganizationIdAndFormIdAndFieldKey":
                return fields.values().stream().anyMatch(f -> f.getOrganizationId().equals(a[0])
                        && f.getFormId().equals(a[1]) && f.getFieldKey().equals(a[2]));
            case "countByOrganizationIdAndFormId":
                return fields.values().stream()
                        .filter(f -> f.getOrganizationId().equals(a[0]) && f.getFormId().equals(a[1])).count();
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    private Object submissionCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "save": {
                CustomFormSubmission s = (CustomFormSubmission) a[0];
                if (s.getId() == null) {
                    s.setId(UUID.randomUUID());
                }
                submissions.put(s.getId(), s);
                return s;
            }
            case "existsByOrganizationIdAndFormIdAndSubmittedBy":
                return submissions.values().stream().anyMatch(s -> s.getOrganizationId().equals(a[0])
                        && s.getFormId().equals(a[1]) && a[2].equals(s.getSubmittedBy()));
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    @SuppressWarnings("unchecked")
    private Object targetRoleCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "saveAll": {
                List<FormTargetRole> out = new ArrayList<>();
                for (FormTargetRole row : (Iterable<FormTargetRole>) a[0]) {
                    if (row.getId() == null) {
                        row.setId(UUID.randomUUID());
                    }
                    targetRoles.put(row.getId(), row);
                    out.add(row);
                }
                return out;
            }
            case "findByOrganizationIdAndFormId":
                return targetRoles.values().stream()
                        .filter(t -> t.getOrganizationId().equals(a[0]) && t.getFormId().equals(a[1]))
                        .collect(Collectors.toList());
            case "findByOrganizationIdAndFormIdIn": {
                Collection<UUID> ids = (Collection<UUID>) a[1];
                return targetRoles.values().stream()
                        .filter(t -> t.getOrganizationId().equals(a[0]) && ids.contains(t.getFormId()))
                        .collect(Collectors.toList());
            }
            case "deleteAllByOrganizationIdAndFormId":
                targetRoles.values().removeIf(t -> t.getOrganizationId().equals(a[0]) && t.getFormId().equals(a[1]));
                return null;
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    @SuppressWarnings("unchecked")
    private Object roleCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "findByOrganizationIdAndActiveTrueOrderBySystemRoleDescNameAsc":
                return roles.values().stream()
                        .filter(r -> r.getOrganization().getId().equals(a[0]) && r.isActive())
                        .collect(Collectors.toList());
            case "findByOrganizationIdAndIdIn": {
                Collection<UUID> ids = (Collection<UUID>) a[1];
                return roles.values().stream()
                        .filter(r -> r.getOrganization().getId().equals(a[0]) && ids.contains(r.getId()))
                        .collect(Collectors.toList());
            }
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    private Object assignmentCall(Object proxy, java.lang.reflect.Method method, Object[] a) {
        switch (method.getName()) {
            case "findEffectiveAssignments": {
                UUID userId = (UUID) a[0];
                UUID orgId = (UUID) a[1];
                UUID branchId = (UUID) a[2];
                return assignments.stream()
                        .filter(x -> x.getUser().getId().equals(userId)
                                && x.getOrganization().getId().equals(orgId)
                                && x.getRole().isActive()
                                && (x.getScopeType() == ScopeType.ORGANIZATION
                                || (x.getScopeType() == ScopeType.BRANCH
                                && x.getBranch() != null && x.getBranch().getId().equals(branchId))))
                        .collect(Collectors.toList());
            }
            case "findAllAuthorizationAssignments": {
                UUID userId = (UUID) a[0];
                UUID orgId = (UUID) a[1];
                return assignments.stream()
                        .filter(x -> x.getUser().getId().equals(userId)
                                && x.getOrganization().getId().equals(orgId)
                                && x.getRole().isActive())
                        .collect(Collectors.toList());
            }
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }
}
