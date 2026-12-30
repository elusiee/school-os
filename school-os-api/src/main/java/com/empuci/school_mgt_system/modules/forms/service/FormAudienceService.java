package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.modules.forms.dto.response.FormRoleSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.FormTargetRole;
import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.repository.FormTargetRoleRepository;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Evaluates and persists per-form access control and role-based audience targeting.
 *
 * <p>All role checks query current active database role assignments in the authenticated user's
 * school and active branch context rather than cached token claims, so role additions or removals
 * take effect immediately without republishing the form.</p>
 */
@Service
public class FormAudienceService {

    private final RoleRepository roleRepository;
    private final FormTargetRoleRepository targetRoleRepository;
    private final UserRoleAssignmentRepository assignmentRepository;

    public FormAudienceService(RoleRepository roleRepository,
                               FormTargetRoleRepository targetRoleRepository,
                               UserRoleAssignmentRepository assignmentRepository) {
        this.roleRepository = roleRepository;
        this.targetRoleRepository = targetRoleRepository;
        this.assignmentRepository = assignmentRepository;
    }

    public List<FormRoleSummaryResponse> listEligibleRoles(UUID organizationId) {
        return roleRepository.findByOrganizationIdAndActiveTrueOrderBySystemRoleDescNameAsc(organizationId)
                .stream()
                .map(FormAudienceService::toRoleSummary)
                .toList();
    }

    public List<Role> validateAndResolveTargetRoles(UUID organizationId,
                                                    FormAudienceMode audienceMode,
                                                    List<UUID> requestedRoleIds) {
        if (audienceMode == null || audienceMode == FormAudienceMode.ALL) {
            return List.of();
        }
        Set<UUID> uniqueIds = new LinkedHashSet<>();
        if (requestedRoleIds != null) {
            for (UUID id : requestedRoleIds) {
                if (id == null) {
                    throw validationError("One or more selected roles are invalid.");
                }
                uniqueIds.add(id);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw validationError("Select at least one role when targeting selected roles.");
        }

        List<Role> found = roleRepository.findByOrganizationIdAndIdIn(organizationId, uniqueIds);
        Map<UUID, Role> byId = new LinkedHashMap<>();
        for (Role role : found) {
            if (role != null && role.getId() != null) {
                byId.put(role.getId(), role);
            }
        }

        List<Role> resolved = new ArrayList<>(uniqueIds.size());
        for (UUID roleId : uniqueIds) {
            Role role = byId.get(roleId);
            if (role == null
                    || !role.isActive()
                    || role.getOrganization() == null
                    || !organizationId.equals(role.getOrganization().getId())) {
                throw validationError("One or more selected roles are invalid or inactive.");
            }
            resolved.add(role);
        }
        return resolved;
    }

    public void syncTargetRoles(UUID organizationId, UUID formId, List<Role> resolvedRoles) {
        targetRoleRepository.deleteAllByOrganizationIdAndFormId(organizationId, formId);
        if (resolvedRoles == null || resolvedRoles.isEmpty()) {
            return;
        }
        List<FormTargetRole> rows = new ArrayList<>(resolvedRoles.size());
        for (Role role : resolvedRoles) {
            FormTargetRole row = new FormTargetRole();
            row.setOrganizationId(organizationId);
            row.setFormId(formId);
            row.setRoleId(role.getId());
            rows.add(row);
        }
        targetRoleRepository.saveAll(rows);
    }

    public List<FormRoleSummaryResponse> loadTargetRolesForForm(UUID organizationId, UUID formId) {
        return loadTargetRolesByFormId(organizationId, List.of(formId)).getOrDefault(formId, List.of());
    }

    public Map<UUID, List<FormRoleSummaryResponse>> loadTargetRolesByFormId(UUID organizationId,
                                                                            Collection<UUID> formIds) {
        if (formIds == null || formIds.isEmpty()) {
            return Map.of();
        }
        List<FormTargetRole> links = targetRoleRepository.findByOrganizationIdAndFormIdIn(organizationId, formIds);
        if (links.isEmpty()) {
            return Map.of();
        }
        Set<UUID> roleIds = links.stream().map(FormTargetRole::getRoleId).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, Role> rolesById = new LinkedHashMap<>();
        for (Role role : roleRepository.findByOrganizationIdAndIdIn(organizationId, roleIds)) {
            if (role != null && role.getId() != null) {
                rolesById.put(role.getId(), role);
            }
        }
        Map<UUID, List<FormRoleSummaryResponse>> grouped = new LinkedHashMap<>();
        for (FormTargetRole link : links) {
            Role role = rolesById.get(link.getRoleId());
            if (role == null) {
                continue;
            }
            grouped.computeIfAbsent(link.getFormId(), k -> new ArrayList<>()).add(toRoleSummary(role));
        }
        for (List<FormRoleSummaryResponse> list : grouped.values()) {
            list.sort(Comparator.comparing(FormRoleSummaryResponse::name, String.CASE_INSENSITIVE_ORDER));
        }
        return grouped;
    }

    public Set<UUID> loadEffectiveRoleIds(UUID organizationId, UUID userId) {
        if (organizationId == null || userId == null) {
            return Set.of();
        }
        UUID branchId = BranchContext.getBranchId();
        List<UserRoleAssignment> assignments = branchId != null
                ? assignmentRepository.findEffectiveAssignments(userId, organizationId, branchId)
                : assignmentRepository.findAllAuthorizationAssignments(userId, organizationId);

        Set<UUID> roleIds = new LinkedHashSet<>();
        for (UserRoleAssignment assignment : assignments) {
            if (assignment == null || assignment.getRole() == null) {
                continue;
            }
            Role role = assignment.getRole();
            if (!role.isActive()) {
                continue;
            }
            if (role.getOrganization() != null && !organizationId.equals(role.getOrganization().getId())) {
                continue;
            }
            roleIds.add(role.getId());
        }
        if (assignmentRepository.existsActiveSchoolOwner(userId, organizationId)) {
            roleRepository.findByOrganizationIdAndActiveTrueOrderBySystemRoleDescNameAsc(organizationId)
                    .stream()
                    .filter(role -> role != null && role.getId() != null)
                    .forEach(role -> roleIds.add(role.getId()));
        }
        return roleIds;
    }

    public boolean canRespondentAccess(UUID organizationId, UUID userId, CustomForm form) {
        if (form == null
                || form.getPurpose() != FormPurpose.STANDALONE
                || !organizationId.equals(form.getOrganizationId())) {
            return false;
        }
        if (form.getAccessMode() == FormAccessMode.PUBLIC) {
            return true;
        }
        Set<UUID> userRoleIds = loadEffectiveRoleIds(organizationId, userId);
        if (userRoleIds.isEmpty()) {
            return false;
        }
        if (form.getAudienceMode() == null || form.getAudienceMode() == FormAudienceMode.ALL) {
            return true;
        }
        List<FormTargetRole> targets = targetRoleRepository.findByOrganizationIdAndFormId(organizationId, form.getId());
        for (FormTargetRole target : targets) {
            if (userRoleIds.contains(target.getRoleId())) {
                return true;
            }
        }
        return false;
    }

    public boolean canRespondentAccess(CustomForm form,
                                         Set<UUID> userRoleIds,
                                         Map<UUID, List<FormRoleSummaryResponse>> targetRolesByForm) {
        if (form == null || form.getPurpose() != FormPurpose.STANDALONE) {
            return false;
        }
        if (form.getAccessMode() == FormAccessMode.PUBLIC) {
            return true;
        }
        if (userRoleIds == null || userRoleIds.isEmpty()) {
            return false;
        }
        if (form.getAudienceMode() == null || form.getAudienceMode() == FormAudienceMode.ALL) {
            return true;
        }
        List<FormRoleSummaryResponse> targets = targetRolesByForm.getOrDefault(form.getId(), List.of());
        for (FormRoleSummaryResponse target : targets) {
            if (userRoleIds.contains(target.id())) {
                return true;
            }
        }
        return false;
    }

    public static FormRoleSummaryResponse toRoleSummary(Role role) {
        return new FormRoleSummaryResponse(role.getId(), role.getName(), role.getDescription(), role.isSystemRole());
    }

    private static CustomFieldValidationException validationError(String message) {
        Map<String, String> errors = new LinkedHashMap<>();
        errors.put("targetRoleIds", message);
        return new CustomFieldValidationException(errors);
    }
}
