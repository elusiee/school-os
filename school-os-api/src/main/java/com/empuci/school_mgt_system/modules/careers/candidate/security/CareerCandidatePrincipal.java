package com.empuci.school_mgt_system.modules.careers.candidate.security;

import java.util.UUID;

public record CareerCandidatePrincipal(UUID candidateId, String email) {}
