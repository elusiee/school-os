package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventCreateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.entity.CalendarEvent;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalendarEventServiceResourceScopeTest {

    @Mock CalendarEventRepository repository;
    @Mock OrganizationRepository organizationRepository;

    private CalendarEventService service;

    @BeforeEach
    void setUp() {
        service = new CalendarEventService(repository, organizationRepository);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void createEvent_rejectsAnotherBranch() {
        UUID branchId = UUID.randomUUID();
        BranchContext.setBranchId(branchId);
        CalendarEventCreateRequest request = new CalendarEventCreateRequest(
                "Holiday", LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26), true, UUID.randomUUID());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.logEvent(request));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(organizationRepository, repository);
    }

    @Test
    void createEvent_defaultsToActiveBranchWhenBranchIsOmitted() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        Branch branch = Branch.builder().id(branchId).build();
        Organization organization = new Organization();
        organization.setId(orgId);
        organization.setBranches(List.of(branch));
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(organization));
        when(repository.save(any(CalendarEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CalendarEventCreateRequest request = new CalendarEventCreateRequest(
                "Holiday", LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26), true, null);

        service.logEvent(request);

        org.mockito.ArgumentCaptor<CalendarEvent> eventCaptor = org.mockito.ArgumentCaptor.forClass(CalendarEvent.class);
        verify(repository).save(eventCaptor.capture());
        assertEquals(branchId, eventCaptor.getValue().getBranch().getId());
    }

    @Test
    void updateEvent_rejectsEventFromAnotherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID activeBranchId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(activeBranchId);
        CalendarEvent event = event(eventId, orgId, UUID.randomUUID());
        when(repository.findByIdAndOrganizationId(eventId, orgId)).thenReturn(Optional.of(event));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateEvent(eventId, new CalendarEventUpdateRequest("Changed", null, null, null, null)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    void updateEvent_rejectsMovingEventToAnotherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID activeBranchId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(activeBranchId);
        when(repository.findByIdAndOrganizationId(eventId, orgId))
                .thenReturn(Optional.of(event(eventId, orgId, activeBranchId)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateEvent(eventId,
                        new CalendarEventUpdateRequest(null, null, null, null, UUID.randomUUID())));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    void deleteEvent_rejectsEventFromAnotherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        when(repository.findByIdAndOrganizationId(eventId, orgId))
                .thenReturn(Optional.of(event(eventId, orgId, UUID.randomUUID())));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteEvent(eventId));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(repository, never()).delete(any());
    }

    private CalendarEvent event(UUID eventId, UUID orgId, UUID branchId) {
        Organization organization = new Organization();
        organization.setId(orgId);
        Branch branch = Branch.builder().id(branchId).build();
        return CalendarEvent.builder()
                .id(eventId)
                .organization(organization)
                .branch(branch)
                .name("Holiday")
                .startDate(LocalDate.of(2026, 12, 24))
                .endDate(LocalDate.of(2026, 12, 26))
                .isSchoolClosed(true)
                .build();
    }
}
