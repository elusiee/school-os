package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventCreateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse;
import com.empuci.school_mgt_system.modules.academic.entity.CalendarEvent;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CalendarEventService {

    private final CalendarEventRepository repository;
    private final OrganizationRepository organizationRepository;


    @Transactional(readOnly = true)
    public List<CalendarEventResponse> listOrganizationEvents() {
        return repository.findVisibleEvents(TenantContext.getOrganizationId(), BranchContext.getBranchId())
                .stream()
                .map(CalendarEventService::toResponse)
                .toList();
    }

    private static com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse toResponse(CalendarEvent c) {
        return new com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse(
                c.getId(),
                c.getName(),
                c.getStartDate(),
                c.getEndDate(),
                c.getIsSchoolClosed(),
                c.getOrganization() == null ? null : new com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse.Ref(c.getOrganization().getId(), c.getOrganization().getName()),
                c.getBranch()       == null ? null : new com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse.Ref(c.getBranch().getId(),       c.getBranch().getName())
        );
    }

    @Transactional
    public CalendarEvent logEvent(CalendarEventCreateRequest request) {
        if (request.startDate().isAfter(request.endDate())) {
            throw new IllegalArgumentException("Calendar Violation: The start date cannot be placed after the event end date timeline parameters.");
        }

        com.empuci.school_mgt_system.modules.organization.entity.Organization organization =
                organizationRepository.findById(TenantContext.getOrganizationId())
                        .orElseThrow(() -> new RuntimeException("Organization not found"));
        com.empuci.school_mgt_system.modules.organization.entity.Branch branch = request.branchId() == null
                ? null : organization.getBranches().stream().filter(b -> request.branchId().equals(b.getId()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Branch does not belong to this organization"));
        CalendarEvent event = CalendarEvent.builder()
                .organization(organization)
                .branch(branch)
                .name(request.name())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .isSchoolClosed(request.isSchoolClosed() == null || request.isSchoolClosed())
                .build();

        return repository.save(event);
    }

    public boolean checkIfClosed(UUID branchId, LocalDate date) {
        return repository.isSchoolClosedOnDate(TenantContext.getOrganizationId(), branchId, date);
    }

    @Transactional
    public CalendarEvent updateEvent(UUID eventId, CalendarEventUpdateRequest request) {
        CalendarEvent event = repository.findByIdAndOrganizationId(eventId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Calendar event not found"));
        if (request.name() != null) event.setName(request.name());
        if (request.startDate() != null) event.setStartDate(request.startDate());
        if (request.endDate() != null) event.setEndDate(request.endDate());
        if (event.getStartDate().isAfter(event.getEndDate())) {
            throw new IllegalArgumentException("The start date cannot be after the end date");
        }
        if (request.isSchoolClosed() != null) event.setIsSchoolClosed(request.isSchoolClosed());
        if (request.branchId() != null) {
            event.setBranch(organizationRepository.findById(TenantContext.getOrganizationId())
                    .orElseThrow(() -> new RuntimeException("Organization not found")).getBranches().stream()
                    .filter(b -> request.branchId().equals(b.getId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Branch does not belong to this organization")));
        }
        return repository.save(event);
    }

    @Transactional
    public void deleteEvent(UUID eventId) {
        CalendarEvent event = repository.findByIdAndOrganizationId(eventId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Calendar event not found"));
        repository.delete(event);
    }
}
