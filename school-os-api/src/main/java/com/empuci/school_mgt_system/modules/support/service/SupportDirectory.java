package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.support.dto.response.PartyResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Batch name lookups across both identity domains (school users in the school
 * database, platform admins in the admin database). One query per kind per
 * page, never one per row.
 */
@Component
@RequiredArgsConstructor
public class SupportDirectory {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final PlatformAdminRepository platformAdminRepository;

    public Map<UUID, PartyResponse> users(Collection<UUID> ids, boolean withEmail) {
        Map<UUID, PartyResponse> result = new HashMap<>();
        Set<UUID> wanted = clean(ids);
        if (wanted.isEmpty()) return result;
        for (User u : userRepository.findAllById(wanted)) {
            String name = join(u.getFirstName(), u.getLastName());
            result.put(u.getId(), new PartyResponse(
                    u.getId(), name.isBlank() ? u.getEmail() : name, withEmail ? u.getEmail() : null));
        }
        return result;
    }

    public Map<UUID, PartyResponse> admins(Collection<UUID> ids, boolean withEmail, boolean withId) {
        Map<UUID, PartyResponse> result = new HashMap<>();
        Set<UUID> wanted = clean(ids);
        if (wanted.isEmpty()) return result;
        for (PlatformAdmin a : platformAdminRepository.findAllById(wanted)) {
            String name = join(a.getFirstName(), a.getLastName());
            result.put(a.getId(), new PartyResponse(
                    withId ? a.getId() : null,
                    name.isBlank() ? "Support Team" : name,
                    withEmail ? a.getEmail() : null));
        }
        return result;
    }

    public Map<UUID, PartyResponse> organizations(Collection<UUID> ids) {
        Map<UUID, PartyResponse> result = new HashMap<>();
        Set<UUID> wanted = clean(ids);
        if (wanted.isEmpty()) return result;
        for (Organization o : organizationRepository.findAllById(wanted)) {
            result.put(o.getId(), PartyResponse.of(o.getId(), o.getName()));
        }
        return result;
    }

    public Map<UUID, PartyResponse> branches(Collection<UUID> ids) {
        Map<UUID, PartyResponse> result = new HashMap<>();
        Set<UUID> wanted = clean(ids);
        if (wanted.isEmpty()) return result;
        for (Branch b : branchRepository.findAllById(wanted)) {
            result.put(b.getId(), PartyResponse.of(b.getId(), b.getName()));
        }
        return result;
    }

    public Optional<String> userEmail(UUID userId) {
        return userId == null
                ? Optional.empty()
                : userRepository.findById(userId).map(User::getEmail);
    }

    public Optional<String> adminEmail(UUID adminId) {
        return adminId == null
                ? Optional.empty()
                : platformAdminRepository.findById(adminId).map(PlatformAdmin::getEmail);
    }

    private static Set<UUID> clean(Collection<UUID> ids) {
        Set<UUID> out = new HashSet<>();
        if (ids != null) {
            for (UUID id : ids) if (id != null) out.add(id);
        }
        return out;
    }

    private static String join(String first, String last) {
        return ((first == null ? "" : first) + " " + (last == null ? "" : last)).trim();
    }
}
