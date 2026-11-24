package com.empuci.school_mgt_system.modules.admin.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "platform_admin_roles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformAdminRole {

    @EmbeddedId
    private PlatformAdminRoleId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("adminId")
    @JoinColumn(name = "admin_id", nullable = false)
    @JsonIgnore
    private PlatformAdmin admin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("roleId")
    @JoinColumn(name = "role_id", nullable = false)
    @JsonIgnore
    private PlatformRole role;
}
