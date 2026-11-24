package com.empuci.school_mgt_system.modules.identity.dto;

import java.util.UUID;

public record AuthUser(UUID userId, String username) {}
