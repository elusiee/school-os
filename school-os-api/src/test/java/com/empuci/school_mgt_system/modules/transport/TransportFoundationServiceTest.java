package com.empuci.school_mgt_system.modules.transport;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.transport.dto.TransportFoundationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.modules.transport.service.TransportProviderAndFleetService;
import com.empuci.school_mgt_system.modules.transport.service.TransportStaffAndGpsService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransportFoundationServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final AuthenticatedUser actor = new AuthenticatedUser(actorId, orgId, "admin@school.test");

    @Mock OperationalAccessEvaluator accessEvaluator;
    @Mock AuthorizationService authorizationService;
    @Mock UserRepository userRepository;
    @Mock TransportProviderRepository providerRepository;
    @Mock TransportProviderBranchRepository providerBranchRepository;
    @Mock TransportProviderContractRepository contractRepository;
    @Mock TransportProviderHistoryRepository providerHistoryRepository;
    @Mock TransportVehicleRepository vehicleRepository;
    @Mock TransportVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock TransportVehicleDocumentRepository vehicleDocumentRepository;
    @Mock TransportVehicleInspectionRepository inspectionRepository;
    @Mock TransportVehicleMaintenanceRecordRepository maintenanceRepository;
    @Mock TransportVehicleHistoryRepository vehicleHistoryRepository;
    @Mock TransportStaffProfileRepository staffProfileRepository;
    @Mock TransportStaffCredentialRepository credentialRepository;
    @Mock TransportStaffAccessLogRepository staffAccessLogRepository;
    @Mock TransportStaffHistoryRepository staffHistoryRepository;
    @Mock TransportStaffAssignmentRepository staffAssignmentRepository;
    @Mock TransportStaffAssignmentHistoryRepository staffAssignmentHistoryRepository;
    @Mock TransportGpsDeviceRepository gpsDeviceRepository;
    @Mock TransportVehicleGpsAssignmentRepository gpsAssignmentRepository;
    @Mock TransportGpsAssignmentHistoryRepository gpsHistoryRepository;
    @Mock RestrictedAttachmentService restrictedAttachmentService;
    @Mock AuditService auditService;

    @InjectMocks TransportProviderAndFleetService providerAndFleetService;
    @InjectMocks TransportStaffAndGpsService staffAndGpsService;

    @BeforeEach
    void setUp() {
        when(accessEvaluator.requireActiveUser(orgId)).thenReturn(actor);
        when(accessEvaluator.requireOperationalWrite(eq(orgId), eq(branchId), eq(ManagedModule.TRANSPORTATION),
                anyString(), any(), any(), eq(false))).thenReturn(actor);
        when(providerHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(vehicleHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(staffHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(staffAccessLogRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(staffAssignmentHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(gpsHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void providerOwnedVehicleRequiresContractedProvider() {
        UUID schoolProviderId = UUID.randomUUID();
        when(providerRepository.findByIdAndOrganizationId(schoolProviderId, orgId))
                .thenReturn(Optional.of(TransportProvider.builder()
                        .id(schoolProviderId).organizationId(orgId)
                        .ownershipMode(TransportProvider.OwnershipMode.SCHOOL_OWNED)
                        .status(TransportProvider.Status.ACTIVE).build()));

        assertThatThrownBy(() -> providerAndFleetService.createVehicle(orgId, branchId,
                new CreateVehicleRequest(TransportVehicle.OwnershipType.PROVIDER_OWNED, null,
                        "ABC-123", null, null, null, null, 2024,
                        TransportVehicle.VehicleType.BUS, 30, false, null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> providerAndFleetService.createVehicle(orgId, branchId,
                new CreateVehicleRequest(TransportVehicle.OwnershipType.PROVIDER_OWNED, schoolProviderId,
                        "ABC-123", null, null, null, null, 2024,
                        TransportVehicle.VehicleType.BUS, 30, false, null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void failedInspectionMovesVehicleOutOfServiceAndBlocksReactivationWhileMaintenanceOpen() {
        UUID vehicleId = UUID.randomUUID();
        TransportVehicle vehicle = TransportVehicle.builder()
                .id(vehicleId).organizationId(orgId).homeBranchId(branchId)
                .ownershipType(TransportVehicle.OwnershipType.SCHOOL_OWNED)
                .registrationNumber("SCH-01").vehicleType(TransportVehicle.VehicleType.BUS)
                .seatingCapacity(40).status(TransportVehicle.Status.ACTIVE).build();
        when(vehicleRepository.findByIdAndOrganizationIdAndHomeBranchId(vehicleId, orgId, branchId))
                .thenReturn(Optional.of(vehicle));
        when(vehicleRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(inspectionRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        providerAndFleetService.recordInspection(orgId, branchId, new RecordInspectionRequest(
                vehicleId, TransportVehicleInspection.InspectionType.PRE_TRIP,
                TransportVehicleInspection.Result.FAIL, 12000, null, null, "Brake fault"));

        assertThat(vehicle.getStatus()).isEqualTo(TransportVehicle.Status.OUT_OF_SERVICE);

        when(maintenanceRepository
                .countByOrganizationIdAndVehicleIdAndBlocksOperationTrueAndClearedForUseFalseAndStatusNotIn(
                        eq(orgId), eq(vehicleId), anyList())).thenReturn(1L);

        assertThatThrownBy(() -> providerAndFleetService.updateVehicleStatus(orgId, branchId, vehicleId,
                new UpdateVehicleStatusRequest(TransportVehicle.Status.ACTIVE, "Try reactivate")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void staffProfileRejectsDeactivatedOrDuplicateUserAccounts() {
        UUID userId = UUID.randomUUID();
        User inactiveUser = User.builder().id(userId).isActive(false).isArchived(false).build();
        when(userRepository.findByIdAndOrganizationId(userId, orgId)).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> staffAndGpsService.createStaffProfile(orgId, branchId,
                new CreateStaffProfileRequest(userId, TransportStaffProfile.StaffRoleType.DRIVER,
                        TransportStaffProfile.EmploymentType.SCHOOL_EMPLOYED, null, null, null, null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        User activeUser = User.builder().id(userId).isActive(true).isArchived(false).build();
        when(userRepository.findByIdAndOrganizationId(userId, orgId)).thenReturn(Optional.of(activeUser));
        when(staffProfileRepository.existsByOrganizationIdAndUserId(orgId, userId)).thenReturn(true);

        assertThatThrownBy(() -> staffAndGpsService.createStaffProfile(orgId, branchId,
                new CreateStaffProfileRequest(userId, TransportStaffProfile.StaffRoleType.DRIVER,
                        TransportStaffProfile.EmploymentType.SCHOOL_EMPLOYED, null, null, null, null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void staffAssignmentBlocksDeactivatedUserExpiredCredentialAndOverlap() {
        UUID staffId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        TransportStaffProfile profile = TransportStaffProfile.builder()
                .id(staffId).organizationId(orgId).userId(userId).homeBranchId(branchId)
                .staffRoleType(TransportStaffProfile.StaffRoleType.DRIVER)
                .employmentType(TransportStaffProfile.EmploymentType.CONTRACTED)
                .providerId(providerId).status(TransportStaffProfile.Status.ACTIVE).build();
        when(staffProfileRepository.findByIdAndOrganizationId(staffId, orgId)).thenReturn(Optional.of(profile));

        // 1. Archived user rejected even if profile is still ACTIVE
        when(userRepository.findByIdAndOrganizationId(userId, orgId))
                .thenReturn(Optional.of(User.builder().id(userId).isActive(true).isArchived(true).build()));
        assertThatThrownBy(() -> staffAndGpsService.createStaffAssignment(orgId, branchId,
                new CreateStaffAssignmentRequest(staffId, providerId, vehicleId,
                        TransportStaffAssignment.AssignmentRole.PRIMARY_DRIVER, false,
                        LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // 2. Active user but expired mandatory credential rejected
        when(userRepository.findByIdAndOrganizationId(userId, orgId))
                .thenReturn(Optional.of(User.builder().id(userId).isActive(true).isArchived(false).build()));
        when(vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId))
                .thenReturn(Optional.of(TransportVehicle.builder().id(vehicleId).organizationId(orgId)
                        .ownershipType(TransportVehicle.OwnershipType.PROVIDER_OWNED)
                        .providerId(providerId).status(TransportVehicle.Status.ACTIVE).build()));
        when(credentialRepository.findByOrganizationIdAndStaffProfileIdOrderByExpiryDateAsc(orgId, staffId))
                .thenReturn(List.of(TransportStaffCredential.builder()
                        .id(UUID.randomUUID()).credentialType(TransportStaffCredential.CredentialType.DRIVERS_LICENCE)
                        .isMandatory(true)
                        .verificationStatus(TransportStaffCredential.VerificationStatus.VERIFIED)
                        .expiryDate(LocalDate.now().minusDays(1)).build()));
        assertThatThrownBy(() -> staffAndGpsService.createStaffAssignment(orgId, branchId,
                new CreateStaffAssignmentRequest(staffId, providerId, vehicleId,
                        TransportStaffAssignment.AssignmentRole.PRIMARY_DRIVER, false,
                        LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // 3. Valid credential but temporary without end date rejected
        when(credentialRepository.findByOrganizationIdAndStaffProfileIdOrderByExpiryDateAsc(orgId, staffId))
                .thenReturn(List.of());
        assertThatThrownBy(() -> staffAndGpsService.createStaffAssignment(orgId, branchId,
                new CreateStaffAssignmentRequest(staffId, providerId, vehicleId,
                        TransportStaffAssignment.AssignmentRole.RELIEF_DRIVER, true,
                        LocalDate.now(), null, "Cover")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // 4. DB overlap exclusion returns 409 Conflict
        when(staffAssignmentRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("ex_tsa_vehicle_primary_driver_no_overlap"));
        assertThatThrownBy(() -> staffAndGpsService.createStaffAssignment(orgId, branchId,
                new CreateStaffAssignmentRequest(staffId, providerId, vehicleId,
                        TransportStaffAssignment.AssignmentRole.PRIMARY_DRIVER, false,
                        LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void restrictedStaffCredentialsLogDeniedAttemptsAndMaskNumbersWithoutLeakingToAudit() {
        UUID staffId = UUID.randomUUID();
        when(authorizationService.hasPermission(actorId, orgId, branchId, "TRANSPORT_STAFF_DOC_VIEW"))
                .thenReturn(false);

        assertThatThrownBy(() -> staffAndGpsService.listCredentials(orgId, branchId, staffId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ArgumentCaptor<TransportStaffAccessLog> logCaptor = ArgumentCaptor.forClass(TransportStaffAccessLog.class);
        verify(staffAccessLogRepository).saveAndFlush(logCaptor.capture());
        assertThat(logCaptor.getValue().getOutcome()).isEqualTo(TransportStaffAccessLog.Outcome.DENIED);

        when(staffProfileRepository.findByIdAndOrganizationId(staffId, orgId))
                .thenReturn(Optional.of(TransportStaffProfile.builder()
                        .id(staffId).organizationId(orgId).homeBranchId(branchId).build()));
        when(credentialRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        StaffCredentialResponse saved = staffAndGpsService.createCredential(orgId, branchId, staffId,
                new CreateStaffCredentialRequest(TransportStaffCredential.CredentialType.DRIVERS_LICENCE,
                        "State", "DL-9988776655", LocalDate.now(), LocalDate.now().plusYears(2),
                        true, TransportStaffCredential.VerificationStatus.PENDING, "sensitive"));

        assertThat(saved.credentialNumberMasked()).endsWith("6655").doesNotContain("DL-9988");
        verify(auditService).recordForOrganization(eq(orgId), eq(branchId), eq(actorId),
                eq("TRANSPORT_STAFF_CREDENTIAL_ADDED"), eq("TRANSPORT_STAFF_PROFILE"), eq(staffId),
                argThat(d -> !d.contains("6655") && !d.contains("sensitive")));
    }

    @Test
    void moduleDisabledWriteFailsClosedAndRevokedGpsDeviceCannotBind() {
        when(accessEvaluator.requireOperationalWrite(eq(orgId), eq(branchId), eq(ManagedModule.TRANSPORTATION),
                eq("TRANSPORT_PROVIDER_MANAGE"), isNull(), isNull(), eq(false)))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Module disabled"));

        assertThatThrownBy(() -> providerAndFleetService.createProvider(orgId, branchId,
                new CreateProviderRequest("SCH", "School Fleet", TransportProvider.OwnershipMode.SCHOOL_OWNED,
                        null, null, null, null, null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        UUID vehicleId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        when(vehicleRepository.findByIdAndOrganizationIdAndHomeBranchId(vehicleId, orgId, branchId))
                .thenReturn(Optional.of(TransportVehicle.builder().id(vehicleId).organizationId(orgId)
                        .homeBranchId(branchId).status(TransportVehicle.Status.ACTIVE).build()));
        when(gpsDeviceRepository.findByIdAndOrganizationId(deviceId, orgId))
                .thenReturn(Optional.of(TransportGpsDevice.builder().id(deviceId).organizationId(orgId)
                        .deviceType(TransportGpsDevice.DeviceType.DEDICATED_TRACKER)
                        .status(TransportGpsDevice.Status.REVOKED).metadata(Map.of()).build()));

        assertThatThrownBy(() -> staffAndGpsService.bindGpsDeviceToVehicle(orgId, branchId,
                new BindGpsDeviceRequest(vehicleId, deviceId, true, LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }
}
