package com.empuci.school_mgt_system.modules.dashboard.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.dashboard.dto.OrganizationDashboardResponse;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationDashboardService {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentRepository;
    private final BranchRepository branchRepository;
    private final AcademicSessionRepository sessionRepository;
    private final TermRepository termRepository;
    private final ClassesRepository classesRepository;
    private final ClassSectionRepository classSectionRepository;
    private final SubjectRepository subjectRepository;

    @Transactional(readOnly = true)
    public OrganizationDashboardResponse overview() {
        UUID orgId = TenantContext.getOrganizationId();
        var organization = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        long archivedUsers = userRepository.countByOrganizationIdAndIsArchivedTrue(orgId);
        long archivedStudents = studentRepository.countByOrganizationIdAndIsArchivedTrue(orgId);
        long users = userRepository.countByOrganizationId(orgId) - archivedUsers;
        long students = studentRepository.countByOrganizationId(orgId) - archivedStudents;

        List<Branch> branches = branchRepository.findByOrganizationId(orgId).stream()
                .filter(b -> !Boolean.TRUE.equals(b.getIsArchived()))
                .toList();

        List<AcademicSession> sessions = sessionRepository.findByOrganizationId(orgId);
        long activeTerms = 0;
        List<OrganizationDashboardResponse.TermSummary> recentTerms = new ArrayList<>();
        OrganizationDashboardResponse.SessionSummary currentSession = null;

        for (AcademicSession session : sessions) {
            var terms = termRepository.findByAcademicSessionIdOrderBySequenceAsc(session.getId());
            String activeTermName = null;
            for (Term term : terms) {
                boolean archived = term.getStatus() == TermStatus.ARCHIVED;
                if (!archived && term.getStatus() == TermStatus.ACTIVE) {
                    activeTerms++;
                    activeTermName = term.getName();
                }
                if (!archived) {
                    recentTerms.add(new OrganizationDashboardResponse.TermSummary(
                            term.getId(), term.getName(), term.getStatus().name(),
                            session.getName(), term.getStartDate(), term.getEndDate()));
                }
            }
            if (Boolean.TRUE.equals(session.getIsCurrent())) {
                currentSession = new OrganizationDashboardResponse.SessionSummary(
                        session.getId(), session.getName(), session.getStartDate(), session.getEndDate(), activeTermName);
            }
        }
        recentTerms.sort(Comparator.comparing(OrganizationDashboardResponse.TermSummary::startDate,
                Comparator.nullsLast(Comparator.reverseOrder())));
        if (recentTerms.size() > 6) {
            recentTerms = new ArrayList<>(recentTerms.subList(0, 6));
        }

        List<OrganizationDashboardResponse.BranchDistribution> distribution = branches.stream()
                .map(b -> new OrganizationDashboardResponse.BranchDistribution(
                        b.getId(), b.getName(), studentRepository.countByOrganizationIdAndBranchId(orgId, b.getId()),
                        Boolean.TRUE.equals(b.getIsDefault())))
                .toList();

        List<String> alerts = new ArrayList<>();
        if (currentSession == null) {
            alerts.add("No academic session is marked as current.");
        } else if (currentSession.activeTerm() == null) {
            alerts.add("The current academic session has no active term.");
        }
        if (activeTerms == 0) {
            alerts.add("No active term exists in the organization.");
        }
        if (branches.stream().anyMatch(b -> b.getCode() == null || b.getCode().isBlank())) {
            alerts.add("One or more campuses have no code for admission numbers.");
        }

        return new OrganizationDashboardResponse(
                orgId,
                organization.getName(),
                users,
                students,
                branches.size(),
                classesRepository.countActiveByOrganizationId(orgId),
                classSectionRepository.countActiveByOrganizationId(orgId),
                subjectRepository.countActiveByOrganizationId(orgId),
                activeTerms,
                archivedUsers,
                archivedStudents,
                currentSession,
                distribution,
                recentTerms,
                alerts
        );
    }
}
