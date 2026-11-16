package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.CreatePublicRequest;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.UpdateRequestRequest;
import com.empuci.school_mgt_system.modules.legal.entity.DataSubjectRequest;
import com.empuci.school_mgt_system.modules.legal.enums.Relationship;
import com.empuci.school_mgt_system.modules.legal.enums.RequestStatus;
import com.empuci.school_mgt_system.modules.legal.enums.RequestType;
import com.empuci.school_mgt_system.modules.legal.repository.DataSubjectRequestRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DataSubjectRequestServiceTest {

    private final UUID adminId = UUID.randomUUID();

    private DataSubjectRequestRepository requests;
    private LegalMailer mailer;
    private DataSubjectRequestService service;

    @BeforeEach
    void setUp() {
        requests = mock(DataSubjectRequestRepository.class);
        mailer = mock(LegalMailer.class);
        service = new DataSubjectRequestService(requests, mock(UserRepository.class),
                mock(OrganizationRepository.class), mock(SecurityContextHelper.class), mailer);
        ReflectionTestUtils.setField(service, "responseDays", 30L);
        when(requests.nextSequence()).thenReturn(1234L);
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(requests.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private CreatePublicRequest form(RequestType type) {
        return new CreatePublicRequest("Ada Obi", "Ada@Example.com", null, Relationship.PARENT, "Greenfield", type, "please delete");
    }

    private DataSubjectRequest open(RequestType type, RequestStatus status) {
        DataSubjectRequest r = new DataSubjectRequest();
        r.setId(UUID.randomUUID());
        r.setReference("DSR-001234");
        r.setRequesterEmail("ada@example.com");
        r.setRequestType(type);
        r.setStatus(status);
        r.setDueAt(Instant.now().plusSeconds(86400));
        when(requests.findById(r.getId())).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void aPublicRequestGetsAReferenceADueDateAndAConfirmationEmail() {
        var response = service.createPublic(form(RequestType.DELETION));

        assertEquals("DSR-001234", response.reference());
        assertTrue(response.dueAt().isAfter(Instant.now().plusSeconds(29L * 86400)));

        ArgumentCaptor<DataSubjectRequest> saved = ArgumentCaptor.forClass(DataSubjectRequest.class);
        verify(requests).save(saved.capture());
        assertEquals("ada@example.com", saved.getValue().getRequesterEmail());      // normalised
        assertEquals(RequestStatus.RECEIVED, saved.getValue().getStatus());
        verify(mailer).afterCommit(eq("ada@example.com"), anyString(), anyString(), anyString());
    }

    @Test
    void floodingFromOneEmailAddressIsRefused() {
        when(requests.countByRequesterEmailIgnoreCaseAndCreatedAtAfter(eq("ada@example.com"), any())).thenReturn(5L);

        assertThrows(ResponseStatusException.class, () -> service.createPublic(form(RequestType.ACCESS)));
        verify(requests, never()).save(any());
    }

    @Test
    void aRequestCannotBeClosedWithoutSayingWhatWasDone() {
        DataSubjectRequest r = open(RequestType.ACCESS, RequestStatus.IN_REVIEW);

        assertThrows(IllegalArgumentException.class, () ->
                service.update(adminId, r.getId(), new UpdateRequestRequest(RequestStatus.COMPLETED, null, null, null)));
        assertEquals(RequestStatus.IN_REVIEW, r.getStatus());
    }

    @Test
    void aDeletionCannotBeCompletedBeforeIdentityIsVerified() {
        DataSubjectRequest r = open(RequestType.DELETION, RequestStatus.IN_REVIEW);

        assertThrows(ConflictException.class, () ->
                service.update(adminId, r.getId(), new UpdateRequestRequest(RequestStatus.COMPLETED, false, null, "Deleted account data")));
        assertNull(r.getCompletedAt());
    }

    @Test
    void aVerifiedDeletionCanBeCompletedAndTheRequesterIsEmailed() {
        DataSubjectRequest r = open(RequestType.DELETION, RequestStatus.IN_REVIEW);

        service.update(adminId, r.getId(), new UpdateRequestRequest(RequestStatus.COMPLETED, true, null, "Account data deleted; invoices kept for 6 years."));

        assertEquals(RequestStatus.COMPLETED, r.getStatus());
        assertNotNull(r.getCompletedAt());
        assertEquals(adminId, r.getAssignedTo());
        verify(mailer).afterCommit(eq("ada@example.com"), anyString(), anyString(), anyString());
    }

    @Test
    void aClosedRequestCannotBeChanged() {
        DataSubjectRequest r = open(RequestType.ACCESS, RequestStatus.COMPLETED);

        assertThrows(ConflictException.class, () ->
                service.update(adminId, r.getId(), new UpdateRequestRequest(RequestStatus.IN_REVIEW, null, null, null)));
    }
}
