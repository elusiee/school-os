package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.*;
import com.empuci.school_mgt_system.modules.legal.entity.DataSubjectRequest;
import com.empuci.school_mgt_system.modules.legal.enums.Relationship;
import com.empuci.school_mgt_system.modules.legal.enums.RequestStatus;
import com.empuci.school_mgt_system.modules.legal.repository.DataSubjectRequestRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Access / correction / deletion (and other) requests from data subjects. Nothing is deleted automatically:
 * a request is a tracked case with a due date; platform privacy staff verify identity, route school records
 * to the school, act, and record the outcome. Every state change is on the record.
 */
@Service
@RequiredArgsConstructor
public class DataSubjectRequestService {

    private static final int MAX_REQUESTS_PER_EMAIL_PER_DAY = 5;

    private final DataSubjectRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final SecurityContextHelper securityHelper;
    private final LegalMailer mailer;

    @Value("${app.legal.request-response-days:30}")
    private long responseDays;

    // ------------------------------------------------------------------ submitting

    /** From the public form (not signed in). */
    @Transactional
    public RequestReceivedResponse createPublic(CreatePublicRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        guardAgainstFlooding(email);

        DataSubjectRequest r = base(req.name().trim(), email, req.relationship(), req.requestType().name());
        r.setRequesterPhone(blankToNull(req.phone()));
        r.setSchoolName(blankToNull(req.schoolName()));
        r.setRequestType(req.requestType());
        r.setDetails(blankToNull(req.details()));
        return received(requestRepository.save(r));
    }

    /** From a signed-in user: the person and the school come from the session, never the request. */
    @Transactional
    public RequestReceivedResponse createForCurrentUser(CreateOwnRequest req) {
        AuthenticatedUser auth = securityHelper.getAuthenticatedUser();
        User user = userRepository.findById(auth.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String email = user.getEmail().trim().toLowerCase(Locale.ROOT);
        guardAgainstFlooding(email);

        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        DataSubjectRequest r = base(name.isBlank() ? email : name, email,
                req.relationship() == null ? Relationship.OTHER : req.relationship(), req.requestType().name());
        r.setOrganizationId(auth.organizationId());
        r.setUserId(auth.userId());
        r.setRequesterPhone(blankToNull(user.getPhone()));
        r.setRequestType(req.requestType());
        r.setDetails(blankToNull(req.details()));
        organizationRepository.findById(auth.organizationId()).ifPresent(o -> r.setSchoolName(o.getName()));
        return received(requestRepository.save(r));
    }

    // ------------------------------------------------------------------ platform privacy staff

    @Transactional(readOnly = true)
    public Page<DataRequestResponse> list(RequestStatus status, boolean overdueOnly, Pageable pageable) {
        Page<DataSubjectRequest> page = overdueOnly
                ? requestRepository.findOverdue(Instant.now(), pageable)
                : (status == null
                ? requestRepository.findAllByOrderByCreatedAtDesc(pageable)
                : requestRepository.findAllByStatusOrderByCreatedAtDesc(status, pageable));
        Map<UUID, String> orgNames = orgNames(page.getContent());
        return page.map(r -> toResponse(r, orgNames.get(r.getOrganizationId())));
    }

    @Transactional(readOnly = true)
    public DataRequestResponse get(UUID id) {
        DataSubjectRequest r = load(id);
        return toResponse(r, r.getOrganizationId() == null ? null
                : organizationRepository.findById(r.getOrganizationId()).map(Organization::getName).orElse(null));
    }

    @Transactional
    public DataRequestResponse update(UUID adminId, UUID id, UpdateRequestRequest req) {
        DataSubjectRequest r = load(id);
        if (isClosed(r.getStatus())) {
            throw new ConflictException("This request is already " + r.getStatus() + " and can no longer be changed.");
        }
        if (req.identityVerified() != null) r.setIdentityVerified(req.identityVerified());
        if (req.assignedTo() != null) r.setAssignedTo(req.assignedTo());
        if (req.resolutionNote() != null) r.setResolutionNote(blankToNull(req.resolutionNote()));

        if (req.status() != null && req.status() != r.getStatus()) {
            if (isClosed(req.status())) {
                if (r.getResolutionNote() == null) {
                    throw new IllegalArgumentException("Record what was done (resolutionNote) before closing the request");
                }
                if (req.status() == RequestStatus.COMPLETED && r.getRequestType().name().equals("DELETION")
                        && !r.isIdentityVerified()) {
                    throw new ConflictException("Verify the requester's identity before completing a deletion request");
                }
                r.setCompletedAt(Instant.now());
            }
            r.setStatus(req.status());
            if (r.getAssignedTo() == null) r.setAssignedTo(adminId);

            switch (req.status()) {
                case FORWARDED_TO_SCHOOL -> mailer.afterCommit(r.getRequesterEmail(),
                        "Your data request " + r.getReference(), "Your request was passed to your school",
                        "Your request " + r.getReference() + " concerns records held by your school, which decides how to respond. "
                                + "We have passed it to the school and will carry out the school's instructions.");
                case COMPLETED, REJECTED -> mailer.afterCommit(r.getRequesterEmail(),
                        "Your data request " + r.getReference(), "Your request has been closed",
                        "Your request " + r.getReference() + " is now " + req.status().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                                + ".\n\n" + r.getResolutionNote());
                default -> { /* internal steps do not e-mail the requester */ }
            }
        }
        return get(requestRepository.saveAndFlush(r).getId());
    }

    // ------------------------------------------------------------------ internals

    private DataSubjectRequest base(String name, String email, Relationship relationship, String type) {
        DataSubjectRequest r = new DataSubjectRequest();
        r.setReference(String.format("DSR-%06d", requestRepository.nextSequence()));
        r.setRequesterName(name);
        r.setRequesterEmail(email);
        r.setRelationship(relationship);
        r.setStatus(RequestStatus.RECEIVED);
        r.setDueAt(Instant.now().plus(Duration.ofDays(responseDays)));
        return r;
    }

    private RequestReceivedResponse received(DataSubjectRequest r) {
        mailer.afterCommit(r.getRequesterEmail(), "We received your request " + r.getReference(),
                "We received your data request",
                "Your reference number is " + r.getReference() + ".\n\n"
                        + "We will check your identity and reply within " + responseDays + " days. "
                        + "Please keep this reference if you contact us about the request.");
        return new RequestReceivedResponse(r.getReference(), r.getDueAt(),
                "Your request has been received. A confirmation was sent to your email address.");
    }

    private void guardAgainstFlooding(String email) {
        long recent = requestRepository.countByRequesterEmailIgnoreCaseAndCreatedAtAfter(
                email, Instant.now().minus(Duration.ofDays(1)));
        if (recent >= MAX_REQUESTS_PER_EMAIL_PER_DAY) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many requests from this email address today. Please try again tomorrow.");
        }
    }

    private DataSubjectRequest load(UUID id) {
        return requestRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Request not found"));
    }

    private Map<UUID, String> orgNames(java.util.List<DataSubjectRequest> requests) {
        return organizationRepository.findAllById(requests.stream().map(DataSubjectRequest::getOrganizationId)
                        .filter(java.util.Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Organization::getId, Organization::getName));
    }

    private static boolean isClosed(RequestStatus s) {
        return s == RequestStatus.COMPLETED || s == RequestStatus.REJECTED;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static DataRequestResponse toResponse(DataSubjectRequest r, String organizationName) {
        boolean overdue = !isClosed(r.getStatus()) && r.getDueAt().isBefore(Instant.now());
        return new DataRequestResponse(r.getId(), r.getReference(), r.getRequestType(), r.getStatus(),
                r.getRelationship(), r.getRequesterName(), r.getRequesterEmail(), r.getRequesterPhone(),
                r.getSchoolName(), r.getOrganizationId(), organizationName, r.getUserId(), r.getDetails(),
                r.isIdentityVerified(), r.getAssignedTo(), r.getResolutionNote(), overdue, r.getDueAt(),
                r.getCreatedAt(), r.getUpdatedAt(), r.getCompletedAt());
    }
}
