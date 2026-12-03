package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;

public record StudentIdCardStatusResponse(boolean active, Integer cardVersion, Instant issuedAt) {}
