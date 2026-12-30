package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateMovementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.enums.GateClassification;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateLocationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupReleaseRecordRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class GateServiceStateTransitionTest {

    private final GateEventRepository eventRepository = mock(GateEventRepository.class);
    private final GateConfigurationRepository configurationRepository = mock(GateConfigurationRepository.class);
    private final GateLocationRepository locationRepository = mock(GateLocationRepository.class);
    private final PickupReleaseRecordRepository releaseRepository = mock(PickupReleaseRecordRepository.class);
    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final GatePolicyEvaluator gatePolicyEvaluator = mock(GatePolicyEvaluator.class);
    private final GateService service = new GateService(
            eventRepository, configurationRepository, locationRepository, releaseRepository,
            studentRepository, branchRepository, organizationRepository, userRepository, mock(AuditService.class),
            mock(AssetService.class), gatePolicyEvaluator, eventPublisher);

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();

    @BeforeEach
    void setContext() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(Branch.builder().id(branchId).timezone("America/Los_Angeles").build()));
        when(studentRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(StudentProfile.builder().id(studentId).isArchived(false).build()));
        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true, false, false, false, java.util.List.of(),
                        "No school restriction or active pickup requirement applies."));
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void updatesAndReturnsConfiguredPickupCredentialLengths() {
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(Branch.builder().id(branchId).build())
                .pickupCredentialCodeLength(6)
                .pickupCredentialSecretLength(6)
                .build();
        when(configurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(configurationRepository.save(any(GateConfiguration.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.updateSettings(branchId, new GateSettingsUpdateRequest(
                null, null, null, null, null, null, null, 10, 8,
                null, null, null, null, null, null), null);

        assertThat(response.pickupCredentialCodeLength()).isEqualTo(10);
        assertThat(response.pickupCredentialSecretLength()).isEqualTo(8);
        assertThat(configuration.getPickupCredentialCodeLength()).isEqualTo(10);
        assertThat(configuration.getPickupCredentialSecretLength()).isEqualTo(8);
    }

    @Test
    void rejectsDuplicateArrivalForStudentAlreadyInside() {
        when(eventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder().eventType(GateEventType.ARRIVAL).build()));

        assertThatThrownBy(() -> service.recordArrival(new GateMovementRequest(studentId, null, null, null), null))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("already recorded on campus");
        verify(eventRepository, never()).save(any());
    }

    @Test
    void rejectsDirectDepartureBeforeChangingCampusState() {
        assertThatThrownBy(() -> service.recordDeparture(new GateMovementRequest(studentId, null, null, null), null))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("student dismissal confirmation or verified pickup");
        verify(eventRepository, never()).save(any());
    }

    @Test
    void disabledPickupVerificationDoesNotReenableDirectDeparture() {
        when(configurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(GateConfiguration.builder().pickupVerificationRequired(false).build()));
        assertThatThrownBy(() -> service.recordDeparture(new GateMovementRequest(studentId, null, null, null), null))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("student dismissal confirmation or verified pickup");
        verify(eventRepository, never()).save(any());
    }

    @Test
    void lateArrivalsUseTheBranchesLocalDayBoundary() {
        ZoneId branchZone = ZoneId.of("America/Los_Angeles");
        LocalDate schoolDay = LocalDate.of(2024, 3, 10);
        Instant expectedStart = schoolDay.atStartOfDay(branchZone).toInstant();
        when(eventRepository.findLateArrivals(eq(organizationId), eq(branchId), any(Instant.class), any(Instant.class)))
                .thenReturn(new ArrayList<>());

        service.lateArrivals(branchId, schoolDay);

        org.mockito.ArgumentCaptor<Instant> start = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(eventRepository).findLateArrivals(eq(organizationId), eq(branchId), start.capture(), any(Instant.class));
        assertThat(start.getValue()).isEqualTo(expectedStart);
    }

    @Test
    void campusSearchUsesBranchLocalArrivalDateAndClassScope() {
        UUID classSectionId = UUID.randomUUID();
        LocalDate schoolDay = LocalDate.of(2024, 3, 10);
        Instant start = schoolDay.atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
        Instant end = schoolDay.plusDays(1).atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
        when(eventRepository.findCurrentCampusPage(eq(organizationId), eq(branchId), eq("%ada%"),
                eq(classSectionId), eq(start), eq(end), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(), PageRequest.of(0, 20), 0));

        assertThat(service.campus(branchId, 0, 20, " Ada ", classSectionId, schoolDay)).isEmpty();
        verify(eventRepository).findCurrentCampusPage(eq(organizationId), eq(branchId), eq("%ada%"),
                eq(classSectionId), eq(start), eq(end), any(Pageable.class));
    }

    @Test
    void campusWithoutDateUsesTypedUnboundedWindowInsteadOfNullTimestampParameters() {
        when(eventRepository.findCurrentCampusPage(eq(organizationId), eq(branchId), isNull(), isNull(),
                any(Instant.class), any(Instant.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(), PageRequest.of(0, 20), 0));

        service.campus(branchId, 0, 20);

        org.mockito.ArgumentCaptor<Instant> from = org.mockito.ArgumentCaptor.forClass(Instant.class);
        org.mockito.ArgumentCaptor<Instant> to = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(eventRepository).findCurrentCampusPage(eq(organizationId), eq(branchId), isNull(), isNull(),
                from.capture(), to.capture(), any(Pageable.class));
        assertThat(from.getValue()).isEqualTo(Instant.parse("0001-01-01T00:00:00Z"));
        assertThat(to.getValue()).isEqualTo(Instant.parse("9999-12-31T23:59:59.999999Z"));
    }

    @Test
    void campusResponseUsesStudentPolicyAlongsideLegacyBranchSetting() {
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .firstName("Ada")
                .lastName("Learner")
                .admissionNumber("A-1")
                .build();
        GateEvent arrival = GateEvent.builder()
                .studentProfile(student)
                .eventType(GateEventType.ARRIVAL)
                .eventTime(Instant.parse("2024-03-10T08:00:00Z"))
                .build();
        when(eventRepository.findCurrentCampusPage(eq(organizationId), eq(branchId), isNull(), isNull(),
                any(Instant.class), any(Instant.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(arrival), PageRequest.of(0, 20), 1));

        var defaultPolicyResponse = service.campus(branchId, 0, 20).getFirst();
        assertThat(defaultPolicyResponse.pickupVerificationRequired()).isTrue();
        assertThat(defaultPolicyResponse.effectivePickupRequired()).isFalse();
        assertThat(defaultPolicyResponse.ordinaryReleaseBlocked()).isFalse();
        assertThat(defaultPolicyResponse.policyEvaluationAvailable()).isTrue();

        when(configurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(GateConfiguration.builder().pickupVerificationRequired(false).build()));
        var legacyDisabledResponse = service.campus(branchId, 0, 20).getFirst();
        assertThat(legacyDisabledResponse.pickupVerificationRequired()).isFalse();
        assertThat(legacyDisabledResponse.effectivePickupRequired()).isFalse();

        when(gatePolicyEvaluator.evaluateForDisplay(any(), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.REQUIRE_PICKUP,
                        false, true, false, false, java.util.List.of(),
                        "A matching pickup requirement applies."));
        var studentPickupRequiredResponse = service.campus(branchId, 0, 20).getFirst();
        assertThat(studentPickupRequiredResponse.pickupVerificationRequired()).isFalse();
        assertThat(studentPickupRequiredResponse.effectivePickupRequired()).isTrue();
    }

    @Test
    void activitySearchPassesTheClassificationAndClassFiltersToTheRepository() {
        UUID classSectionId = UUID.randomUUID();
        Instant from = Instant.parse("2024-01-01T00:00:00Z");
        Instant to = Instant.parse("2024-01-02T00:00:00Z");
        when(eventRepository.searchActivity(eq(organizationId), eq(branchId), eq(from), eq(to),
                eq(GateEventType.DEPARTURE), eq(GateEventMethod.MANUAL), isNull(),
                eq(GateClassification.EARLY_DEPARTURE), eq(classSectionId), eq("%ada%"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(), PageRequest.of(0, 20), 0));

        service.activity(branchId, from, to, 0, 20, GateEventType.DEPARTURE, GateEventMethod.MANUAL,
                null, GateClassification.EARLY_DEPARTURE, classSectionId, "Ada");

        verify(eventRepository).searchActivity(eq(organizationId), eq(branchId), eq(from), eq(to),
                eq(GateEventType.DEPARTURE), eq(GateEventMethod.MANUAL), isNull(),
                eq(GateClassification.EARLY_DEPARTURE), eq(classSectionId), eq("%ada%"), any(Pageable.class));
    }

    @Test
    void pickupReportUsesBranchLocalInclusiveDateRangeAndFilters() {
        UUID classSectionId = UUID.randomUUID();
        LocalDate fromDate = LocalDate.of(2024, 3, 10);
        LocalDate toDate = LocalDate.of(2024, 3, 11);
        Instant expectedFrom = fromDate.atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
        Instant expectedTo = toDate.plusDays(1).atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
        when(releaseRepository.searchReport(eq(organizationId), eq(branchId), eq(expectedFrom), eq(expectedTo),
                eq(PickupReleaseStatus.EXCEPTIONAL), eq(classSectionId), eq("%ada%"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(), PageRequest.of(0, 20), 0));

        service.pickupReport(branchId, fromDate, toDate, 0, 20, "exceptional", classSectionId, " Ada ");

        org.mockito.ArgumentCaptor<Pageable> pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(releaseRepository).searchReport(eq(organizationId), eq(branchId), eq(expectedFrom), eq(expectedTo),
                eq(PickupReleaseStatus.EXCEPTIONAL), eq(classSectionId), eq("%ada%"), pageable.capture());
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.unsorted());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void reconciliationListsOpenArrivalsBeforeBranchLocalSchoolDay() {
        UUID classSectionId = UUID.randomUUID();
        LocalDate schoolDay = LocalDate.of(2024, 3, 10);
        Instant expectedDayStart = schoolDay.atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant();
        when(eventRepository.findOpenArrivalsBeforeDay(eq(organizationId), eq(branchId), eq(expectedDayStart),
                eq("%ada%"), eq(classSectionId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(), PageRequest.of(0, 20), 0));

        service.reconciliation(branchId, schoolDay, 0, 20, " Ada ", classSectionId);

        verify(eventRepository).findOpenArrivalsBeforeDay(eq(organizationId), eq(branchId), eq(expectedDayStart),
                eq("%ada%"), eq(classSectionId), any(Pageable.class));
    }

    @Test
    void pickupReportRejectsReversedDateRange() {
        assertThatThrownBy(() -> service.pickupReport(branchId, LocalDate.of(2024, 3, 11),
                LocalDate.of(2024, 3, 10), 0, 20, null, null, null))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("date range");
        verifyNoInteractions(releaseRepository);
    }
}
