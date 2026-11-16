package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.VenueRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Resolves and validates the organisation, branch and academic references used by both
 * scheduling domains. Every lookup is tenant/branch constrained; callers never trust a raw
 * identifier supplied by the client.
 */
@Service
@RequiredArgsConstructor
public class ScheduleAccessService {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final TermRepository termRepository;
    private final ClassSectionRepository classSectionRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final VenueRepository venueRepository;
    private final SecurityContextHelper securityContextHelper;

    public UUID organizationId() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required.");
        }
        return id;
    }

    public UUID branchId() {
        UUID id = BranchContext.getBranchId();
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The X-Active-Branch header is required for this operation.");
        }
        return id;
    }

    public Organization organization() {
        return organizationRepository.findById(organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found."));
    }

    public Branch branch() {
        return branchRepository.findByIdAndOrganizationId(branchId(), organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
    }

    public AcademicSession academicSession(UUID id) {
        return academicSessionRepository.findByIdAndOrganizationId(id, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Academic session not found."));
    }

    public Term term(UUID id) {
        return termRepository.findByIdAndOrganizationId(id, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Academic term not found."));
    }

    public ClassSection classSection(UUID id) {
        return classSectionRepository.findByIdAndBranchId(id, branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Class section not found on this branch."));
    }

    public Subject subject(UUID id) {
        return subjectRepository.findByIdAndOrganizationId(id, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject not found."));
    }

    public User staff(UUID id) {
        return userRepository.findByOrganizationIdAndId(organizationId(), id)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found."));
    }

    public User currentActor() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return userRepository.findByOrganizationIdAndId(organizationId(), userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found."));
    }

    public Venue venue(UUID id) {
        return venueRepository.findByIdAndBranchId(id, branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found on this branch."));
    }

    public static String displayName(User user) {
        if (user == null) {
            return null;
        }
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isBlank() ? user.getEmail() : name;
    }
}
