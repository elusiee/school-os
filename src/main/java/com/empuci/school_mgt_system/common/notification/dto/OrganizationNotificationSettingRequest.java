package com.empuci.school_mgt_system.common.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrganizationNotificationSettingRequest {

    @NotBlank(message = "Setting group is required")
    private String settingGroup; // "EMAIL" or "SMS"

    @NotEmpty(message = "Settings config payload key-values cannot be empty")
    private Map<String, String> configurations; // Key-Value structural pair configuration mapping
}
