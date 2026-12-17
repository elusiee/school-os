package com.empuci.school_mgt_system.modules.careers.vacancy.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyPageResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyRequest;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.repository.CareerVacancyRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SchoolCareerVacancyService {

    public static final String SCHOOL_WIDE_RECRUITMENT_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";

    private final CareerVacancyRepository vacancyRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;

    @Transactional(readOnly = true)
    public CareerVacancyPageResponse<CareerVacancyResponse> list(String q, CareerVacancyStatus status, int page, int size) {
        UUID orgId = requireOrg();
        UUID branchScope = requireBranchScopeForRead();
        Page<CareerVacancy> result = vacancyRepository.searchForOrganization(orgId, branchScope, status, blankToNull(q),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by(Sort.Direction.DESC, "createdAt")));
        return new CareerVacancyPageResponse<>(result.map(CareerVacancyResponse::from).getContent(), result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CareerVacancyResponse get(UUID vacancyId) {
        return CareerVacancyResponse.from(requireVacancyForRead(vacancyId));
    }

    @Transactional
    public CareerVacancyResponse create(CareerVacancyRequest request) {
        UUID orgId = requireOrg();
        Organization org = organizationRepository.findById(orgId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        CareerVacancy vacancy = new CareerVacancy();
        apply(vacancy, request, org);
        vacancy.setStatus(CareerVacancyStatus.DRAFT);
        vacancy.setCreatedBy(securityContextHelper.getAuthenticatedUserId());
        vacancy.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        return CareerVacancyResponse.from(vacancyRepository.save(vacancy));
    }

    @Transactional
    public CareerVacancyResponse update(UUID vacancyId, CareerVacancyRequest request) {
        CareerVacancy vacancy = requireVacancyForWrite(vacancyId);
        apply(vacancy, request, vacancy.getOrganization());
        vacancy.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        return CareerVacancyResponse.from(vacancyRepository.save(vacancy));
    }

    @Transactional
    public CareerVacancyResponse publish(UUID vacancyId) {
        CareerVacancy vacancy = requireVacancyForWrite(vacancyId);
        if (vacancy.getStatus() == CareerVacancyStatus.ARCHIVED) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Archived vacancy cannot be published");
        vacancy.setStatus(CareerVacancyStatus.PUBLISHED);
        if (vacancy.getPublishedAt() == null) vacancy.setPublishedAt(Instant.now());
        vacancy.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        return CareerVacancyResponse.from(vacancyRepository.save(vacancy));
    }

    @Transactional
    public CareerVacancyResponse close(UUID vacancyId) {
        CareerVacancy vacancy = requireVacancyForWrite(vacancyId);
        vacancy.setStatus(CareerVacancyStatus.CLOSED);
        vacancy.setClosesAt(Instant.now());
        vacancy.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        return CareerVacancyResponse.from(vacancyRepository.save(vacancy));
    }

    @Transactional
    public CareerVacancyResponse archive(UUID vacancyId) {
        CareerVacancy vacancy = requireVacancyForWrite(vacancyId);
        vacancy.setStatus(CareerVacancyStatus.ARCHIVED);
        vacancy.setArchivedAt(Instant.now());
        vacancy.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        return CareerVacancyResponse.from(vacancyRepository.save(vacancy));
    }

    private void apply(CareerVacancy vacancy, CareerVacancyRequest request, Organization org) {
        vacancy.setOrganization(org);
        vacancy.setTitle(request.title().trim());
        vacancy.setDepartment(blankToNull(request.department()));
        vacancy.setJobCategory(blankToNull(request.jobCategory()));
        vacancy.setEmploymentType(request.employmentType().trim());
        vacancy.setWorkMode(blankToNull(request.workMode()));
        vacancy.setLocation(blankToNull(request.location()));
        vacancy.setSummary(blankToNull(request.summary()));
        vacancy.setDescription(request.description().trim());
        vacancy.setRequirements(blankToNull(request.requirements()));
        vacancy.setResponsibilities(blankToNull(request.responsibilities()));
        vacancy.setClosesAt(request.closesAt());

        UUID activeBranch = BranchContext.getBranchId();
        if (request.branchId() != null) {
            Branch branch = branchRepository.findById(request.branchId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch not found"));
            if (branch.getOrganization() == null || !org.getId().equals(branch.getOrganization().getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch does not belong to this organization");
            }
            if (activeBranch != null && !activeBranch.equals(branch.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this branch vacancy");
            }
            if (activeBranch == null) {
                requireAllCampusesScope();
                requireSchoolWideRecruitmentPermission();
            }
            vacancy.setBranch(branch);
        } else {
            // Whole-school vacancy: explicit All Campuses scope plus school-wide permission.
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
            if (activeBranch != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted recruiters cannot manage whole-school vacancies");
            }
            vacancy.setBranch(null);
        }
    }

    private CareerVacancy requireVacancyForRead(UUID vacancyId) {
        UUID orgId = requireOrg();
        CareerVacancy vacancy = vacancyRepository.findByIdAndOrganizationId(vacancyId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vacancy not found"));
        enforceRecordAccess(vacancy.getBranch() == null ? null : vacancy.getBranch().getId());
        return vacancy;
    }

    private CareerVacancy requireVacancyForWrite(UUID vacancyId) {
        CareerVacancy vacancy = requireVacancyForRead(vacancyId);
        if (vacancy.getBranch() == null) {
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
            if (BranchContext.getBranchId() != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted recruiters cannot manage whole-school vacancies");
            }
        }
        return vacancy;
    }

    private void enforceRecordAccess(UUID recordBranchId) {
        UUID activeBranch = BranchContext.getBranchId();
        if (recordBranchId == null) {
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
            if (activeBranch != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted recruiters cannot access whole-school recruitment records");
            }
            return;
        }
        if (activeBranch != null && !activeBranch.equals(recordBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this branch recruitment record");
        }
        if (activeBranch == null) {
            // Cross-branch by-ID access requires explicit All Campuses scope and permission.
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
        }
    }

    private UUID requireBranchScopeForRead() {
        UUID activeBranch = BranchContext.getBranchId();
        if (activeBranch != null) return activeBranch;
        // A missing branch header is never an implicit grant of school-wide access.
        requireAllCampusesScope();
        requireSchoolWideRecruitmentPermission();
        return null; // explicit All Campuses scope + permission => all org records
    }

    private void requireAllCampusesScope() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "All Campuses recruitment scope is required for this operation");
        }
    }

    private void requireSchoolWideRecruitmentPermission() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        // Also allow org-scope assignment when no branch context is active.
        if (!allowed) {
            allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        }
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission is required for whole-school recruitment records");
        }
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}
