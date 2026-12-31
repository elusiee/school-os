package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourceLevelAuthorizationTest {

    @Test
    void allowsGrantedResourceAndDeniesOtherResourceInSameBranch() {
        SecurityContextHelper sec = mock(SecurityContextHelper.class);
        UserRepository users = mock(UserRepository.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        ModuleActivationService activation = mock(ModuleActivationService.class);

        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID allowedBuilding = UUID.randomUUID();
        UUID otherBuilding = UUID.randomUUID();
        UUID allowedVehicle = UUID.randomUUID();
        UUID otherVehicle = UUID.randomUUID();

        when(sec.getAuthenticatedUser()).thenReturn(new AuthenticatedUser(userId, orgId, "staff@school.test"));
        when(users.findByIdAndOrganizationId(userId, orgId))
                .thenReturn(Optional.of(User.builder().id(userId).isActive(true).isArchived(false).build()));

        when(auth.hasResourceAccess(userId, orgId, branchId, "HOSTEL_ROLL_CALL_RECORD",
                ResourceType.HOSTEL_BUILDING, allowedBuilding)).thenReturn(true);
        when(auth.hasResourceAccess(userId, orgId, branchId, "HOSTEL_ROLL_CALL_RECORD",
                ResourceType.HOSTEL_BUILDING, otherBuilding)).thenReturn(false);

        when(auth.hasResourceAccess(userId, orgId, branchId, "TRANSPORT_VEHICLE_INSPECT",
                ResourceType.TRANSPORT_VEHICLE, allowedVehicle)).thenReturn(true);
        when(auth.hasResourceAccess(userId, orgId, branchId, "TRANSPORT_VEHICLE_INSPECT",
                ResourceType.TRANSPORT_VEHICLE, otherVehicle)).thenReturn(false);

        OperationalAccessEvaluator evaluator = new OperationalAccessEvaluator(sec, users, auth, activation);

        // Allowed resource passes
        assertThat(evaluator.requireOperationalWrite(orgId, branchId, ManagedModule.HOSTEL,
                "HOSTEL_ROLL_CALL_RECORD", ResourceType.HOSTEL_BUILDING, allowedBuilding, false).userId())
                .isEqualTo(userId);
        assertThat(evaluator.requireOperationalWrite(orgId, branchId, ManagedModule.TRANSPORTATION,
                "TRANSPORT_VEHICLE_INSPECT", ResourceType.TRANSPORT_VEHICLE, allowedVehicle, false).userId())
                .isEqualTo(userId);

        // Other resource in the SAME branch is rejected with 403
        assertThatThrownBy(() -> evaluator.requireOperationalWrite(orgId, branchId, ManagedModule.HOSTEL,
                "HOSTEL_ROLL_CALL_RECORD", ResourceType.HOSTEL_BUILDING, otherBuilding, false))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        assertThatThrownBy(() -> evaluator.requireOperationalWrite(orgId, branchId, ManagedModule.TRANSPORTATION,
                "TRANSPORT_VEHICLE_INSPECT", ResourceType.TRANSPORT_VEHICLE, otherVehicle, false))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
