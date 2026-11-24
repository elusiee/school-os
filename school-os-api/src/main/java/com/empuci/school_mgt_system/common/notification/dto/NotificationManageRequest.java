package com.empuci.school_mgt_system.common.notification.dto;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
public record NotificationManageRequest(@NotBlank String title, @NotBlank String message,
                                        UUID targetUserId, String targetRole) {}
