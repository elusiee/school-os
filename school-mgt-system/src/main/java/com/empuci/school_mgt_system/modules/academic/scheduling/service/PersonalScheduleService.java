package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentSessionService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PersonalTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.StudentAssessmentScheduleResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.service.TimetableService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side personal schedule views. Identity is always resolved from the authenticated
 * principal; a student identifier supplied by a parent is verified against the existing
 * parent-student mapping before any data is returned.
 *
 * <p>Student profiles in this codebase are not linked to login accounts, so a signed-in user is
 * treated as staff. Student/parent access is provided through the verified child endpoints.</p>
 */
@Service
@RequiredArgsConstructor
public class PersonalScheduleService {

    private final ScheduleAccessService access;
    private final TimetableEntryRepository timetableEntryRepository;
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ParentStudentMappingRepository parentStudentMappingRepository;

    @Transactional(readOnly = true)
    public List<PersonalTimetableResponse> myTimetable(UUID termId) {
        User actor = access.currentActor();
        List<TimetableEntry> entries = timetableEntryRepository.findPublishedByTeacher(
                access.branchId(), actor.getId(), termId);
        return groupTimetable(entries);
    }

    @Transactional(readOnly = true)
    public List<AssessmentSessionResponse> myAssessments(UUID termId, LocalDate from, LocalDate to) {
        User actor = access.currentActor();
        List<UUID> sectionIds = classSectionSubjectRepository.findByTeacherId(actor.getId())
                .stream()
                .map(ClassSectionSubject::getClassSection)
                .map(ClassSection::getId)
                .distinct()
                .toList();
        if (sectionIds.isEmpty()) {
            return List.of();
        }
        return sessionRepository.findPublishedForClassSectionsBetween(
                        access.branchId(), sectionIds, from, to)
                .stream()
                .map(AssessmentSessionService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AssessmentSessionResponse> myInvigilation(LocalDate from, LocalDate to) {
        User actor = access.currentActor();
        UUID branchId = access.branchId();
        Map<UUID, AssessmentSession> sessions = new LinkedHashMap<>();
        for (AssessmentInvigilator invigilator : invigilatorRepository.findPublishedForUser(actor.getId())) {
            AssessmentSession session = invigilator.getSession();
            if (session == null || session.getVersion() == null
                    || session.getVersion().getAssessment() == null) {
                continue;
            }
            if (!branchId.equals(session.getVersion().getAssessment().getBranch().getId())) {
                continue;
            }
            if (from != null && session.getAssessmentDate().isBefore(from)) {
                continue;
            }
            if (to != null && session.getAssessmentDate().isAfter(to)) {
                continue;
            }
            sessions.putIfAbsent(session.getId(), session);
        }
        return sessions.values().stream()
                .map(AssessmentSessionService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PersonalTimetableResponse> childTimetable(UUID studentId, UUID termId) {
        StudentProfile student = requireLinkedStudent(studentId);
        ClassSection section = student.getCurrentClassSection();
        if (section == null) {
            return List.of();
        }
        List<TimetableEntry> entries = timetableEntryRepository.findPublishedBySection(
                student.getBranch().getId(), section.getId(), termId);
        return groupTimetable(entries);
    }

    @Transactional(readOnly = true)
    public StudentAssessmentScheduleResponse childAssessments(UUID studentId, LocalDate from,
                                                               LocalDate to) {
        StudentProfile student = requireLinkedStudent(studentId);
        Set<UUID> seen = new LinkedHashSet<>();
        List<AssessmentSessionResponse> sessions = new ArrayList<>();
        for (AssessmentCandidate candidate : candidateRepository.findPublishedForStudent(student.getId())) {
            AssessmentSession session = candidate.getSession();
            if (session == null || !Boolean.TRUE.equals(candidate.getIncluded())) {
                continue;
            }
            if (from != null && session.getAssessmentDate().isBefore(from)) {
                continue;
            }
            if (to != null && session.getAssessmentDate().isAfter(to)) {
                continue;
            }
            if (seen.add(session.getId())) {
                sessions.add(AssessmentSessionService.toResponse(session));
            }
        }
        return new StudentAssessmentScheduleResponse(
                student.getId(),
                ((student.getFirstName() == null ? "" : student.getFirstName()) + " "
                        + (student.getLastName() == null ? "" : student.getLastName())).trim(),
                sessions);
    }

    private StudentProfile requireLinkedStudent(UUID studentId) {
        UUID parentId = access.currentActor().getId();
        UUID organizationId = access.organizationId();
        // Verify the relationship before loading any schedule data.
        parentStudentMappingRepository.findByParentStudentAndOrganization(
                        parentId, studentId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You are not linked to this student."));
        StudentProfile student = studentProfileRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found."));
        if (student.getOrganization() == null
                || !organizationId.equals(student.getOrganization().getId())) {
            throw new ResourceNotFoundException("Student not found.");
        }
        return student;
    }

    private List<PersonalTimetableResponse> groupTimetable(List<TimetableEntry> entries) {
        Map<UUID, List<TimetableEntry>> byVersion = new LinkedHashMap<>();
        for (TimetableEntry entry : entries) {
            byVersion.computeIfAbsent(entry.getVersion().getId(), ignored -> new ArrayList<>())
                    .add(entry);
        }
        List<PersonalTimetableResponse> responses = new ArrayList<>();
        for (List<TimetableEntry> group : byVersion.values()) {
            TimetableVersion version = group.get(0).getVersion();
            ClassSection section = group.get(0).getClassSection();
            responses.add(new PersonalTimetableResponse(
                    version.getTimetable().getId(),
                    version.getTimetable().getName(),
                    section.getId(),
                    section.getName(),
                    version.getTimetable().getTerm().getName(),
                    version.getId(),
                    version.getVersionNumber(),
                    version.getPublishedAt(),
                    version.getPeriodSnapshot(),
                    group.stream().map(TimetableService::toEntryResponse).toList()));
        }
        return responses;
    }
}
