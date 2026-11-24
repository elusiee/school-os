package com.empuci.school_mgt_system.modules.media.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SetLogoRequest(@NotNull(message = "assetId is required") UUID assetId) {}
