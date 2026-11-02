package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformOrganizationCreateRequest {
    @NotBlank private String name;
    @NotBlank private String slug;
    @NotBlank @Email private String email;
    private String address;
    private String phone;
    @NotNull private UUID planId;
}
