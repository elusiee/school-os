package com.empuci.school_mgt_system.modules.transport;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxAdminController;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxRepository;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.modules.transport.service.TransportAllocationService;
import com.empuci.school_mgt_system.modules.transport.service.TransportProviderAndFleetService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FinalCompletionVerificationTest {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void outboxAdminIsolatesTenantAndRetriesOnlyFailedOrDeadLetter() {
        UUID orgId = UUID.randomUUID();
        UUID otherEventId = UUID.randomUUID();
        UUID deadEventId = UUID.randomUUID();
        UUID pubEventId = UUID.randomUUID();

        DomainEventOutboxRepository repo = mock(DomainEventOutboxRepository.class);
        DomainEventOutboxAdminController ctrl = new DomainEventOutboxAdminController(repo);

        // Missing tenant context rejected with 401
        assertThatThrownBy(() -> ctrl.summary())
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        TenantContext.setOrganizationId(orgId);
        // Cross-tenant event lookup returns 404
        when(repo.findByIdAndOrganizationId(otherEventId, orgId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> ctrl.retryEvent(otherEventId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        // Already PUBLISHED cannot be retried
        when(repo.findByIdAndOrganizationId(pubEventId, orgId))
                .thenReturn(Optional.of(DomainEventOutbox.builder().id(pubEventId).organizationId(orgId)
                        .status(DomainEventOutbox.Status.PUBLISHED).build()));
        assertThatThrownBy(() -> ctrl.retryEvent(pubEventId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // DEAD_LETTER resets cleanly to PENDING with attemptCount=0
        DomainEventOutbox dead = DomainEventOutbox.builder().id(deadEventId).organizationId(orgId)
                .domain("HOSTEL").eventType("HOSTEL_LEAVE_APPROVED").aggregateType("LEAVE")
                .aggregateId(UUID.randomUUID()).idempotencyKey("k1")
                .status(DomainEventOutbox.Status.DEAD_LETTER).attemptCount(8)
                .lastError("NO_HANDLER_REGISTERED: HOSTEL_LEAVE_APPROVED").recordedAt(Instant.now()).build();
        when(repo.findByIdAndOrganizationId(deadEventId, orgId)).thenReturn(Optional.of(dead));
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        var res = ctrl.retryEvent(deadEventId).getBody();
        assertThat(res).isNotNull();
        assertThat(res.status()).isEqualTo(DomainEventOutbox.Status.PENDING);
        assertThat(res.attemptCount()).isZero();
    }

    @Test
    void parentRouteAndStopLookupEnforcesLinkedChildAndBranchActiveRoutes() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        UUID unlinkedId = UUID.randomUUID();
        UUID activeRouteId = UUID.randomUUID();
        UUID draftRouteId = UUID.randomUUID();
        UUID revId = UUID.randomUUID();

        var evaluator = mock(OperationalAccessEvaluator.class);
        var mappings = mock(ParentStudentMappingRepository.class);
        var students = mock(StudentProfileRepository.class);
        var routes = mock(TransportRouteRepository.class);
        var stops = mock(TransportRouteStopRepository.class);

        when(evaluator.requireActiveUser(orgId)).thenReturn(new AuthenticatedUser(parentId, orgId, "p@s.test"));
        when(mappings.findByParentStudentAndOrganization(parentId, unlinkedId, orgId)).thenReturn(Optional.empty());
        when(mappings.findByParentStudentAndOrganization(parentId, childId, orgId))
                .thenReturn(Optional.of(ParentStudentMapping.builder().build()));
        when(students.findByIdAndOrganizationId(childId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(childId).branch(Branch.builder().id(branchId).build()).build()));

        when(routes.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)).thenReturn(List.of(
                TransportRoute.builder().id(activeRouteId).code("R1").name("North")
                        .directionMode(TransportRoute.DirectionMode.ROUND_TRIP)
                        .status(TransportRoute.Status.ACTIVE).currentRevisionId(revId).build(),
                TransportRoute.builder().id(draftRouteId).code("R2").name("Draft")
                        .directionMode(TransportRoute.DirectionMode.AM_ONLY)
                        .status(TransportRoute.Status.DRAFT).currentRevisionId(UUID.randomUUID()).build()));
        when(routes.findByIdAndOrganizationIdAndBranchId(activeRouteId, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder().id(activeRouteId)
                        .status(TransportRoute.Status.ACTIVE).currentRevisionId(revId).build()));
        when(stops.findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(orgId, branchId, revId))
                .thenReturn(List.of(
                        TransportRouteStop.builder().id(UUID.randomUUID()).stopSequence(1).stopName("Active Stop")
                                .pickupEligible(true).dropoffEligible(false).isActive(true).build(),
                        TransportRouteStop.builder().id(UUID.randomUUID()).stopSequence(2).stopName("Hidden Inactive")
                                .pickupEligible(true).dropoffEligible(true).isActive(false).build()));

        var svc = new TransportAllocationService(
                evaluator, null, null, students, mappings, routes, null, stops, null, null, null, null);

        assertThatThrownBy(() -> svc.listParentChildRoutes(orgId, unlinkedId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        var routeOpts = svc.listParentChildRoutes(orgId, childId);
        assertThat(routeOpts).hasSize(1);
        assertThat(routeOpts.get(0).code()).isEqualTo("R1");

        var stopOpts = svc.listParentChildRouteStops(orgId, childId, activeRouteId);
        assertThat(stopOpts).hasSize(1);
        assertThat(stopOpts.get(0).stopName()).isEqualTo("Active Stop");
    }

    @Test
    void vehicleDocUploadEnforcesVehicleResourceScopeAndDownloadUsesRestrictedDomain() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID attId = UUID.randomUUID();

        var evaluator = mock(OperationalAccessEvaluator.class);
        var docs = mock(TransportVehicleDocumentRepository.class);
        var restricted = mock(RestrictedAttachmentService.class);

        TransportVehicleDocument doc = TransportVehicleDocument.builder()
                .id(docId).organizationId(orgId).branchId(branchId).vehicleId(vehicleId)
                .attachmentId(attId).build();
        when(docs.findByIdAndOrganizationIdAndBranchId(docId, orgId, branchId)).thenReturn(Optional.of(doc));
        when(docs.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(restricted.upload(any(), eq(RestrictedAttachmentDomain.TRANSPORT_VEHICLE_DOC),
                eq("TRANSPORT_VEHICLE_DOCUMENT"), eq(docId), eq(branchId), isNull()))
                .thenReturn(new RestrictedAttachmentService.RestrictedMetadata(
                        attId, RestrictedAttachmentDomain.TRANSPORT_VEHICLE_DOC,
                        "TRANSPORT_VEHICLE_DOCUMENT", docId, branchId, "ins.pdf", "application/pdf", 10L, null, Instant.now()));
        when(restricted.download(attId, RestrictedAttachmentDomain.TRANSPORT_VEHICLE_DOC, branchId))
                .thenReturn(new RestrictedAttachmentService.RestrictedContent("ins.pdf", "application/pdf", new byte[]{1, 2}, "abc"));

        var svc = new TransportProviderAndFleetService(
                evaluator, null, null, null, null, null, null, docs, null, null, null, null, null, null, restricted, null);

        MockMultipartFile file = new MockMultipartFile("file", "ins.pdf", "application/pdf", new byte[]{1, 2});
        svc.uploadVehicleDocumentAttachment(orgId, branchId, docId, file);
        verify(evaluator).requireOperationalWrite(orgId, branchId, ManagedModule.TRANSPORTATION,
                "TRANSPORT_VEHICLE_MANAGE", ResourceType.TRANSPORT_VEHICLE, vehicleId, false);

        var downloaded = svc.downloadVehicleDocumentAttachment(orgId, branchId, docId);
        assertThat(downloaded.fileName()).isEqualTo("ins.pdf");
    }
}
