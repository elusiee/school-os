package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class PlatformAdminRoleId implements Serializable {

    @Column(name = "admin_id")
    private UUID adminId;

    @Column(name = "role_id")
    private UUID roleId;
}
