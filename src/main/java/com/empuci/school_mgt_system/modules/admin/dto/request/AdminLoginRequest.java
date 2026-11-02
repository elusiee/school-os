package com.empuci.school_mgt_system.modules.admin.dto.request;

public record AdminLoginRequest(
    String email,
    String password
) {
}
