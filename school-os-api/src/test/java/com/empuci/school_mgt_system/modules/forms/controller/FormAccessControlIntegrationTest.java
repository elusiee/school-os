package com.empuci.school_mgt_system.modules.forms.controller;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.SchedulePublicSettingsRepository;
import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.repository.CustomFormSubmissionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermissionId;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration test executing Flyway V72, Spring Security, Tenant/Branch interceptors,
 * PostgreSQL persistence, and audit logging inside a rolled-back transaction.
 */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1",
        "server.tomcat.threads.max=100",
        "server.tomcat.processor-cache=100"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class FormAccessControlIntegrationTest {

    private static final String ORIGIN = "http://localhost:5173";

    @MockitoBean(name = "schoolFlyway")
    private Flyway schoolFlyway;

    @MockitoBean(name = "adminFlyway")
    private Flyway adminFlyway;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @MockitoBean
    private PlanEntitlementService planEntitlementService;

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleAssignmentRepository assignmentRepository;
    @Autowired private SchedulePublicSettingsRepository publicSettingsRepository;
    @Autowired private CustomFormSubmissionRepository submissionRepository;
    @Autowired private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Organization orgA;
    private Organization orgB;
    private Branch branchA1;
    private Branch branchA2;
    private Branch branchB1;
    private Role adminRole;
    private Role teacherRole;
    private Role customClubRole;
    private Role parentRole;
    private Role inactiveRole;
    private Role orgBRole;
    private User adminUser;
    private User teacherUser;
    private User customRoleUser;
    private User parentUser;
    private User orgBUser;
    private UserRoleAssignment teacherAssignment;

    @BeforeEach
    void setUp() {
        when(planEntitlementService.enforcementEnabled()).thenReturn(false);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        orgA = organizationRepository.save(Organization.builder()
                .name("Form Test School " + suffix)
                .slug("form-test-" + suffix)
                .hasBranches(true)
                .subscriptionTier(SubscriptionTier.BASIC)
                .lifecycleStatus(OrganizationLifecycleStatus.ACTIVE)
                .build());
        branchA1 = branchRepository.save(Branch.builder()
                .organization(orgA).name("Campus 1").isDefault(true).isArchived(false).build());
        branchA2 = branchRepository.save(Branch.builder()
                .organization(orgA).name("Campus 2").isDefault(false).isArchived(false).build());
        orgA.setDefaultBranchId(branchA1.getId());
        organizationRepository.save(orgA);

        // Explicitly set public_forms_enabled = false to verify per-form PUBLIC access works independently.
        publicSettingsRepository.save(SchedulePublicSettings.builder()
                .organization(orgA)
                .branch(branchA1)
                .publicTimetableEnabled(false)
                .publicAssessmentsEnabled(false)
                .publicFormsEnabled(false)
                .build());

        orgB = organizationRepository.save(Organization.builder()
                .name("Other School " + suffix)
                .slug("other-test-" + suffix)
                .hasBranches(false)
                .subscriptionTier(SubscriptionTier.BASIC)
                .lifecycleStatus(OrganizationLifecycleStatus.ACTIVE)
                .build());
        branchB1 = branchRepository.save(Branch.builder()
                .organization(orgB).name("Other Campus").isDefault(true).isArchived(false).build());

        adminRole = createRole(orgA, "FORM_ADMIN_" + suffix, true, true, Set.of(
                "FORM_VIEW", "FORM_CREATE", "FORM_UPDATE", "FORM_PUBLISH",
                "FORM_SUBMIT", "FORM_SUBMISSION_VIEW"));
        teacherRole = createRole(orgA, "TEACHER", true, true, Set.of("FORM_SUBMIT"));
        customClubRole = createRole(orgA, "ROBOTICS_MENTOR_" + suffix, false, true, Set.of("FORM_SUBMIT"));
        parentRole = createRole(orgA, "PARENT", true, true, Set.of("FORM_SUBMIT"));
        inactiveRole = createRole(orgA, "RETIRED_" + suffix, false, false, Set.of("FORM_SUBMIT"));
        orgBRole = createRole(orgB, "FORM_ADMIN_" + suffix, true, true, Set.of(
                "FORM_VIEW", "FORM_CREATE", "FORM_UPDATE", "FORM_PUBLISH", "FORM_SUBMIT"));

        adminUser = createUser(orgA, "admin-" + suffix + "@test.local");
        teacherUser = createUser(orgA, "teacher-" + suffix + "@test.local");
        customRoleUser = createUser(orgA, "mentor-" + suffix + "@test.local");
        parentUser = createUser(orgA, "parent-" + suffix + "@test.local");
        orgBUser = createUser(orgB, "other-" + suffix + "@test.local");

        assignOrgRole(orgA, adminUser, adminRole);
        teacherAssignment = assignBranchRole(orgA, branchA1, teacherUser, teacherRole);
        assignOrgRole(orgA, customRoleUser, customClubRole);
        assignOrgRole(orgA, parentUser, parentRole);
        assignOrgRole(orgB, orgBUser, orgBRole);

        entityManager.flush();
        entityManager.clear();
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void audienceRolesEndpointListsActiveSchoolRolesOnlyForFormCreatorsWithoutRoleView() throws Exception {
        MvcResult result = mockMvc.perform(get("/{slug}/api/v1/forms/audience-roles", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rolesNode = objectMapper.readTree(result.getResponse().getContentAsString());
        List<UUID> returnedIds = new java.util.ArrayList<>();
        rolesNode.forEach(n -> returnedIds.add(UUID.fromString(n.get("id").asText())));

        assertThat(returnedIds).contains(adminRole.getId(), teacherRole.getId(), customClubRole.getId(), parentRole.getId());
        assertThat(returnedIds).doesNotContain(inactiveRole.getId(), orgBRole.getId());
    }

    @Test
    void publicFormWorksWithoutGlobalSettingAndBypassesSelectedRolesWhilePrivateRejectsAnonymous() throws Exception {
        // 1. Reject invalid empty SELECTED configuration
        String invalidSelected = """
                {
                  "title": "Broken Form",
                  "accessMode": "PRIVATE",
                  "audienceMode": "SELECTED",
                  "targetRoleIds": [],
                  "allowMultipleSubmissions": true
                }
                """;
        mockMvc.perform(post("/{slug}/api/v1/forms", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidSelected))
                .andExpect(status().isBadRequest());

        // 2. Reject cross-school targetRoleIds
        String crossOrgRole = """
                {
                  "title": "Cross Org Role Form",
                  "accessMode": "PRIVATE",
                  "audienceMode": "SELECTED",
                  "targetRoleIds": ["%s"],
                  "allowMultipleSubmissions": true
                }
                """.formatted(orgBRole.getId());
        mockMvc.perform(post("/{slug}/api/v1/forms", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crossOrgRole))
                .andExpect(status().isBadRequest());

        // 3. Create PUBLIC form with SELECTED roles (draft first -> not publicly accessible!)
        String createPublicSelected = """
                {
                  "title": "Open Showcase",
                  "description": "Public sign-up",
                  "accessMode": "PUBLIC",
                  "audienceMode": "SELECTED",
                  "targetRoleIds": ["%s"],
                  "allowMultipleSubmissions": true,
                  "fields": [
                    { "fieldKey": "guest_name", "label": "Guest name", "type": "TEXT", "required": true }
                  ]
                }
                """.formatted(teacherRole.getId());

        MvcResult createdRes = mockMvc.perform(post("/{slug}/api/v1/forms", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPublicSelected))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.accessMode").value("PUBLIC"))
                .andExpect(jsonPath("$.audienceMode").value("SELECTED"))
                .andReturn();

        UUID publicFormId = UUID.fromString(objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText());

        // Draft must not be publicly accessible
        MvcResult draftPublicRes = mockMvc.perform(get("/{slug}/api/v1/public/forms/{id}", orgA.getSlug(), publicFormId))
                .andReturn();
        int draftStatus = draftPublicRes.getResponse().getStatus();
        String draftBody = draftPublicRes.getResponse().getContentAsString();
        org.slf4j.LoggerFactory.getLogger(FormAccessControlIntegrationTest.class)
                .error("DRAFT_PUBLIC_STATUS={} BODY={}", draftStatus, draftBody);
        assertThat(draftStatus)
                .withFailMessage("Draft public form should be 404 but was %s; body=%s", draftStatus, draftBody)
                .isEqualTo(404);

        // Publish -> public endpoint works even though schedule_public_settings.public_forms_enabled = false
        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/publish", orgA.getSlug(), publicFormId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/{slug}/api/v1/public/forms/{id}", orgA.getSlug(), publicFormId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Open Showcase"));

        // Anonymous submission succeeds with submittedBy = null
        mockMvc.perform(post("/{slug}/api/v1/public/forms/{id}/submissions", orgA.getSlug(), publicFormId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"guest_name\":\"Anonymous Visitor\"}}"))
                .andExpect(status().isCreated());

        List<CustomFormSubmission> publicSubs = submissionRepository
                .findByOrganizationIdAndFormIdOrderByCreatedAtDesc(orgA.getId(), publicFormId,
                        org.springframework.data.domain.PageRequest.of(0, 10)).getContent();
        assertThat(publicSubs).hasSize(1);
        assertThat(publicSubs.get(0).getSubmittedBy()).isNull();

        // Authenticated non-target user (parent) can also submit a PUBLIC + SELECTED form
        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/submissions", orgA.getSlug(), publicFormId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(parentUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"guest_name\":\"Signed In Parent\"}}"))
                .andExpect(status().isCreated());

        // Switch form to PRIVATE -> anonymous access immediately returns 404 (not leaking existence)
        String switchToPrivate = """
                {
                  "title": "Open Showcase",
                  "description": "Now private",
                  "opensAt": null,
                  "closesAt": null,
                  "allowMultipleSubmissions": true,
                  "accessMode": "PRIVATE",
                  "audienceMode": "SELECTED",
                  "targetRoleIds": ["%s", "%s"]
                }
                """.formatted(teacherRole.getId(), customClubRole.getId());

        mockMvc.perform(put("/{slug}/api/v1/forms/{id}", orgA.getSlug(), publicFormId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(switchToPrivate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessMode").value("PRIVATE"))
                .andExpect(jsonPath("$.audienceMode").value("SELECTED"));

        mockMvc.perform(get("/{slug}/api/v1/public/forms/{id}", orgA.getSlug(), publicFormId))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/{slug}/api/v1/public/forms/{id}/submissions", orgA.getSlug(), publicFormId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"guest_name\":\"Anon\"}}"))
                .andExpect(status().isNotFound());

        // Unauthenticated attempt on authenticated fill/submit endpoints is rejected (401)
        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgA.getSlug(), publicFormId)
                        .header("Origin", ORIGIN))
                .andExpect(status().isUnauthorized());

        // Audit trail captured CREATE + UPDATE_ACCESS
        List<AuditLog> audits = entityManager.createQuery(
                        "SELECT a FROM AuditLog a WHERE a.organization.id = :orgId AND a.entityId = :formId ORDER BY a.createdAt ASC",
                        AuditLog.class)
                .setParameter("orgId", orgA.getId())
                .setParameter("formId", publicFormId)
                .getResultList();
        assertThat(audits).extracting(AuditLog::getAction).contains("CREATE", "UPDATE_ACCESS");
        assertThat(audits).anySatisfy(a -> assertThat(a.getDetails()).contains("previous=[access=PUBLIC").contains("new=[access=PRIVATE"));
    }

    @Test
    void privateSelectedEnforcesRolesBranchContextRevocationSensitiveFieldsAndCrossOrg() throws Exception {
        String createPrivate = """
                {
                  "title": "Mentor & Teacher Check-In",
                  "accessMode": "PRIVATE",
                  "audienceMode": "SELECTED",
                  "targetRoleIds": ["%s", "%s"],
                  "allowMultipleSubmissions": false,
                  "fields": [
                    { "fieldKey": "topic", "label": "Topic", "type": "TEXT", "required": true },
                    { "fieldKey": "medical_note", "label": "Medical note", "type": "TEXT", "required": false, "sensitive": true }
                  ]
                }
                """.formatted(teacherRole.getId(), customClubRole.getId());

        MvcResult createdRes = mockMvc.perform(post("/{slug}/api/v1/forms", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPrivate))
                .andExpect(status().isCreated())
                .andReturn();
        UUID formId = UUID.fromString(objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/publish", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA)))
                .andExpect(status().isOk());

        // Non-targeted role (parent) cannot see in /available, cannot load /fill (404), cannot submit (404)
        mockMvc.perform(get("/{slug}/api/v1/forms/available", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(parentUser, orgA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(parentUser, orgA)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/submissions", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(parentUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"topic\":\"Bypass\"}}"))
                .andExpect(status().isNotFound());

        // Custom role user qualifies and submits; submittedBy matches user ID
        mockMvc.perform(get("/{slug}/api/v1/forms/available", orgA.getSlug())
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(customRoleUser, orgA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(formId.toString()));

        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/submissions", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(customRoleUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"topic\":\"Robotics\",\"medical_note\":\"Peanut allergy\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.submittedBy").value(customRoleUser.getId().toString()));

        // Single-submission rule still enforced independently
        mockMvc.perform(post("/{slug}/api/v1/forms/{id}/submissions", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(customRoleUser, orgA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":{\"topic\":\"Second try\"}}"))
                .andExpect(status().isConflict());

        // Sensitive field remains hidden when reviewer lacks FORM_SENSITIVE_VIEW
        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/submissions", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(adminUser, orgA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].answers.topic").value("Robotics"))
                .andExpect(jsonPath("$.content[0].answers.medical_note").doesNotExist());

        // Teacher has BRANCH role on branchA1 -> authorized in branchA1, denied in branchA2 (no role there)
        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("X-Active-Branch", branchA1.getId().toString())
                        .header("Authorization", "Bearer " + token(teacherUser, orgA)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("X-Active-Branch", branchA2.getId().toString())
                        .header("Authorization", "Bearer " + token(teacherUser, orgA)))
                .andExpect(status().isForbidden());

        // Revoking teacher's targeted role (while keeping another active role with FORM_SUBMIT) takes effect immediately
        assignmentRepository.delete(teacherAssignment);
        assignBranchRole(orgA, branchA1, teacherUser, parentRole);
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgA.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("X-Active-Branch", branchA1.getId().toString())
                        .header("Authorization", "Bearer " + token(teacherUser, orgA)))
                .andExpect(status().isNotFound());

        // Cross-org access from Org B returns 404
        mockMvc.perform(get("/{slug}/api/v1/forms/{id}/fill", orgB.getSlug(), formId)
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token(orgBUser, orgB)))
                .andExpect(status().isNotFound());
    }

    private Role createRole(Organization org, String name, boolean systemRole, boolean active, Set<String> permCodes) {
        Role role = roleRepository.save(Role.builder()
                .organization(org)
                .name(name)
                .description(name + " role")
                .systemRole(systemRole)
                .active(active)
                .build());
        Map<String, Permission> permsByCode = new java.util.HashMap<>();
        for (Permission p : permissionRepository.findAll()) {
            permsByCode.put(p.getCode(), p);
        }
        for (String code : permCodes) {
            Permission p = permsByCode.get(code);
            assertThat(p).as("Permission %s must exist in DB", code).isNotNull();
            role.getRolePermissions().add(RolePermission.builder()
                    .id(new RolePermissionId(role.getId(), p.getId()))
                    .role(role)
                    .permission(p)
                    .build());
        }
        return roleRepository.save(role);
    }

    private User createUser(Organization org, String email) {
        return userRepository.save(User.builder()
                .organization(org)
                .email(email)
                .passwordHash("hashed")
                .firstName("Test")
                .lastName("User")
                .isActive(true)
                .isArchived(false)
                .build());
    }

    private UserRoleAssignment assignOrgRole(Organization org, User user, Role role) {
        return assignmentRepository.save(UserRoleAssignment.builder()
                .organization(org)
                .user(user)
                .role(role)
                .scopeType(ScopeType.ORGANIZATION)
                .branch(null)
                .build());
    }

    private UserRoleAssignment assignBranchRole(Organization org, Branch branch, User user, Role role) {
        return assignmentRepository.save(UserRoleAssignment.builder()
                .organization(org)
                .user(user)
                .role(role)
                .scopeType(ScopeType.BRANCH)
                .branch(branch)
                .build());
    }

    private String token(User user, Organization org) {
        return jwtService.generateToken(user, org);
    }
}
