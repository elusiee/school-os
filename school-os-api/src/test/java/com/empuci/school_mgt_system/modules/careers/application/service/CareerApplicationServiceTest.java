package com.empuci.school_mgt_system.modules.careers.application.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.careers.application.dto.CareerApplicationSubmitRequest;
import com.empuci.school_mgt_system.modules.careers.application.entity.*;
import com.empuci.school_mgt_system.modules.careers.application.repository.*;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateAccountRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateDocumentRepository;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.repository.CareerVacancyRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CareerApplicationServiceTest {

    @Mock CareerApplicationRepository applicationRepository;
    @Mock CareerApplicationDocumentRepository documentRepository;
    @Mock CareerApplicationStatusHistoryRepository historyRepository;
    @Mock CareerCandidateAccountRepository candidateRepository;
    @Mock CareerCandidateDocumentRepository candidateDocumentRepository;
    @Mock CareerVacancyRepository vacancyRepository;
    @Mock AssetStorage assetStorage;
    @Mock NotificationService notificationService;
    @Mock VirusScanner virusScanner;

    CareerApplicationService service;

    @BeforeEach
    void setUp() {
        service = new CareerApplicationService(applicationRepository, documentRepository, historyRepository,
                candidateRepository, candidateDocumentRepository, vacancyRepository, assetStorage, notificationService, virusScanner);
    }

    @Test
    void submitReturnsConflictWhenUniqueConstraintRaceOccurs() {
        UUID candidateId = UUID.randomUUID();
        UUID vacancyId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(vacancyId).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).publishedAt(Instant.now().minusSeconds(60)).build();
        when(candidateRepository.findById(candidateId)).thenReturn(Optional.of(candidate));
        when(vacancyRepository.findById(vacancyId)).thenReturn(Optional.of(vacancy));
        ArgumentCaptor<Collection<CareerApplicationStatus>> statusesCaptor = ArgumentCaptor.forClass(Collection.class);
        when(applicationRepository.existsActiveByCandidateAndVacancy(eq(candidateId), eq(vacancyId), statusesCaptor.capture())).thenReturn(false);
        when(applicationRepository.saveAndFlush(any(CareerApplication.class))).thenThrow(new DataIntegrityViolationException("uq_career_application_active_candidate_vacancy"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.submit(candidateId, new CareerApplicationSubmitRequest(vacancyId, "hi", "080", null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        Collection<CareerApplicationStatus> statuses = statusesCaptor.getValue();
        assertTrue(statuses.contains(CareerApplicationStatus.HIRED));
        assertFalse(statuses.contains(CareerApplicationStatus.WITHDRAWN));
        assertFalse(statuses.contains(CareerApplicationStatus.REJECTED));
    }

    @Test
    void submitRejectsWhenExistingApplicationIsHired() {
        UUID candidateId = UUID.randomUUID();
        UUID vacancyId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(vacancyId).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).publishedAt(Instant.now().minusSeconds(60)).build();
        when(candidateRepository.findById(candidateId)).thenReturn(Optional.of(candidate));
        when(vacancyRepository.findById(vacancyId)).thenReturn(Optional.of(vacancy));
        when(applicationRepository.existsActiveByCandidateAndVacancy(eq(candidateId), eq(vacancyId), anyCollection())).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.submit(candidateId, new CareerApplicationSubmitRequest(vacancyId, "hi", "080", null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(applicationRepository, never()).saveAndFlush(any(CareerApplication.class));
    }

    @Test
    void withdrawnStatusDoesNotBlockNewApplication() {
        assertDuplicateStatusIsExcluded(CareerApplicationStatus.WITHDRAWN);
    }

    @Test
    void rejectedStatusDoesNotBlockNewApplication() {
        assertDuplicateStatusIsExcluded(CareerApplicationStatus.REJECTED);
    }

    private void assertDuplicateStatusIsExcluded(CareerApplicationStatus excludedStatus) {
        UUID candidateId = UUID.randomUUID();
        UUID vacancyId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(vacancyId).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).publishedAt(Instant.now().minusSeconds(60)).build();
        when(candidateRepository.findById(candidateId)).thenReturn(Optional.of(candidate));
        when(vacancyRepository.findById(vacancyId)).thenReturn(Optional.of(vacancy));

        ArgumentCaptor<Collection<CareerApplicationStatus>> statusesCaptor = ArgumentCaptor.forClass(Collection.class);
        when(applicationRepository.existsActiveByCandidateAndVacancy(eq(candidateId), eq(vacancyId), statusesCaptor.capture())).thenReturn(false);
        when(applicationRepository.saveAndFlush(any(CareerApplication.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertDoesNotThrow(() -> service.submit(candidateId, new CareerApplicationSubmitRequest(vacancyId, "hi", "080", null)));
        assertFalse(statusesCaptor.getValue().contains(excludedStatus));
    }

    @Test
    void getMineRejectsOtherCandidatesApplication() {
        UUID candidateId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        when(applicationRepository.findMineById(appId, candidateId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getMine(candidateId, appId));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void downloadRejectsOtherCandidatesDocument() {
        UUID candidateId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        when(applicationRepository.findMineById(appId, candidateId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getOwnedDocumentForDownload(candidateId, appId, docId));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void uploadRejectsMimeSignatureMismatch() {
        UUID candidateId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(UUID.randomUUID()).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).build();
        CareerApplication app = CareerApplication.builder().id(appId).candidate(candidate).vacancy(vacancy).organization(org).status(CareerApplicationStatus.SUBMITTED).build();
        when(applicationRepository.findMineById(appId, candidateId)).thenReturn(Optional.of(app));

        MockMultipartFile bad = new MockMultipartFile("file", "resume.pdf", "application/pdf", "not-a-pdf".getBytes());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadDocument(candidateId, appId, "CV", bad));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(assetStorage, never()).store(anyString(), any());
    }

    @Test
    void uploadRejectsOversizedFile() {
        UUID candidateId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(UUID.randomUUID()).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).build();
        CareerApplication app = CareerApplication.builder().id(appId).candidate(candidate).vacancy(vacancy).organization(org).status(CareerApplicationStatus.SUBMITTED).build();
        when(applicationRepository.findMineById(appId, candidateId)).thenReturn(Optional.of(app));

        byte[] big = new byte[(int) (10L * 1024 * 1024 + 1)];
        big[0] = '%'; big[1] = 'P'; big[2] = 'D'; big[3] = 'F';
        MockMultipartFile file = new MockMultipartFile("file", "big.pdf", "application/pdf", big);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadDocument(candidateId, appId, "CV", file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void uploadRejectsUnsupportedDocumentType() {
        UUID candidateId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(candidateId).emailNormalized("a@b.com").firstName("A").lastName("B").passwordHash("h").active(true).build();
        Organization org = Organization.builder().id(UUID.randomUUID()).name("School").lifecycleStatus(OrganizationLifecycleStatus.ACTIVE).build();
        CareerVacancy vacancy = CareerVacancy.builder().id(UUID.randomUUID()).organization(org).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).build();
        CareerApplication app = CareerApplication.builder().id(appId).candidate(candidate).vacancy(vacancy).organization(org).status(CareerApplicationStatus.SUBMITTED).build();
        when(applicationRepository.findMineById(appId, candidateId)).thenReturn(Optional.of(app));

        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-1.4 valid".getBytes());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadDocument(candidateId, appId, "PASSPORT_SCAN", file));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(assetStorage, never()).store(anyString(), any());
        verify(virusScanner, never()).assertClean(any());
    }
}
