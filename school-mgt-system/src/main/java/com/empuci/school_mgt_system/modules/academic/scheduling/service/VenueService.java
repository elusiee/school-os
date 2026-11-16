package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.request.VenueRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.VenueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.VenueRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Branch-owned classrooms and dedicated examination venues. Venues are shared by both
 * scheduling domains; deactivation keeps historical timetable and assessment records intact.
 */
@Service
@RequiredArgsConstructor
public class VenueService {

    private final VenueRepository venueRepository;
    private final ScheduleAccessService access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<VenueResponse> list(boolean includeInactive, boolean examOnly) {
        List<Venue> venues = includeInactive
                ? venueRepository.findByBranchIdOrderByNameAsc(access.branchId())
                : venueRepository.findByBranchIdAndIsActiveTrueOrderByNameAsc(access.branchId());
        return venues.stream()
                .filter(venue -> !examOnly || Boolean.TRUE.equals(venue.getIsExamVenue()))
                .map(VenueService::toResponse)
                .toList();
    }

    @Transactional
    public VenueResponse create(VenueRequest request) {
        UUID branchId = access.branchId();
        String name = request.name().trim();
        if (venueRepository.existsByBranchIdAndName(branchId, name)) {
            throw new ConflictException("A venue named '" + name + "' already exists on this branch.");
        }
        Venue venue = Venue.builder()
                .organization(access.organization())
                .branch(access.branch())
                .name(name)
                .venueType(request.venueType())
                .capacity(request.capacity())
                .isExamVenue(resolveExamVenue(request))
                .isActive(request.isActive() == null || request.isActive())
                .build();
        Venue saved = venueRepository.save(venue);
        audit.record(access.currentActor(), "CREATE", "VENUE", saved.getId(),
                "Venue created: " + saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public VenueResponse update(UUID venueId, VenueRequest request) {
        UUID branchId = access.branchId();
        Venue venue = requireVenue(venueId, branchId);
        String name = request.name().trim();
        if (venueRepository.existsByBranchIdAndNameAndIdNot(branchId, name, venueId)) {
            throw new ConflictException("A venue named '" + name + "' already exists on this branch.");
        }
        venue.setName(name);
        venue.setVenueType(request.venueType());
        venue.setCapacity(request.capacity());
        venue.setIsExamVenue(resolveExamVenue(request));
        if (request.isActive() != null) {
            venue.setIsActive(request.isActive());
        }
        Venue saved = venueRepository.save(venue);
        audit.record(access.currentActor(), "UPDATE", "VENUE", saved.getId(),
                "Venue updated: " + saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public VenueResponse deactivate(UUID venueId) {
        Venue venue = requireVenue(venueId, access.branchId());
        venue.setIsActive(false);
        Venue saved = venueRepository.save(venue);
        audit.record(access.currentActor(), "ARCHIVE", "VENUE", saved.getId(),
                "Venue deactivated: " + saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public VenueResponse reactivate(UUID venueId) {
        Venue venue = requireVenue(venueId, access.branchId());
        venue.setIsActive(true);
        Venue saved = venueRepository.save(venue);
        audit.record(access.currentActor(), "REACTIVATE", "VENUE", saved.getId(),
                "Venue reactivated: " + saved.getName());
        return toResponse(saved);
    }

    private Venue requireVenue(UUID venueId, UUID branchId) {
        return venueRepository.findByIdAndBranchId(venueId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found on this branch."));
    }

    private boolean resolveExamVenue(VenueRequest request) {
        if (request.isExamVenue() != null) {
            return request.isExamVenue();
        }
        return request.venueType() == VenueType.EXAMINATION_HALL;
    }

    static VenueResponse toResponse(Venue venue) {
        return new VenueResponse(
                venue.getId(),
                venue.getName(),
                venue.getVenueType().name(),
                venue.getCapacity(),
                venue.getIsExamVenue(),
                venue.getIsActive());
    }
}
