package com.empuci.school_mgt_system.modules.admin.security;

import java.util.UUID;

public record AdminAuthenticatedUser(
        UUID adminId,
        String email
) {
}
