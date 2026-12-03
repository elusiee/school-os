package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.Size;

public record PickupCancelRequest(@Size(max = 300) String reason) {}
