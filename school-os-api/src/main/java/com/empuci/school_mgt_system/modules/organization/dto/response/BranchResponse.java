package com.empuci.school_mgt_system.modules.organization.dto.response;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;

import java.util.UUID;

/**
 * Response projection for a campus branch.
 * The parent organization is reduced to {id, name}; class sections and student
 * profiles are never serialized.
 */
public record BranchResponse(
        UUID id,
        String name,
        String code,
        Boolean isDefault,
        Boolean isArchived,
        String address,
        String timezone,
        Ref organization
) {
    public record Ref(UUID id, String name) {}

    public static BranchResponse from(Branch branch) {
        var organization = branch.getOrganization();
        return new BranchResponse(
                branch.getId(),
                branch.getName(),
                branch.getCode(),
                branch.getIsDefault(),
                Boolean.TRUE.equals(branch.getIsArchived()),
                branch.getAddress(),
                branch.getTimezone(),
                organization == null ? null : new Ref(organization.getId(), organization.getName())
        );
    }
}
