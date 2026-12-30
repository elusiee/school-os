package com.empuci.school_mgt_system.modules.academic.questionbank.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumItemType;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeWeek;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeWeekRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumSchemeService;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.CurriculumQuestionContextRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionUpsertRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionReviewRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionImportConfirmRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionImportDecision;
import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionTopicRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankQuestion;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankTopic;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankVersion;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionTopicKind;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus;
import com.empuci.school_mgt_system.modules.academic.questionbank.repository.*;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import java.time.Instant;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuestionBankServiceTest {

    private record JdbcUpdateCall(String sql, Object[] parameters) {}

    private static final UUID ORGANIZATION_ID = UUID.fromString("be9ee3d6-4d96-4d14-a4c6-ae4ad1044884");
    private static final UUID USER_ID = UUID.fromString("f2b137bc-9680-479b-83b0-552092f5ce51");
    private static final UUID QUESTION_ID = UUID.fromString("f5c5b0d5-42ed-445b-bbad-e9eeb3e9a1f2");
    private static final UUID PREVIOUS_VERSION_ID = UUID.fromString("09551395-ef5e-43c6-bfb1-c640a9e80d5c");
    private static final UUID NEW_VERSION_ID = UUID.fromString("edcf90c2-262b-4a2d-bfd5-49a161f1efad");
    private static final UUID SUBJECT_ID = UUID.fromString("d2050360-b93b-40cb-b596-b22db4a2316d");
    private static final UUID SESSION_ID = UUID.fromString("57aa0587-0016-4fa9-8ed9-a21e05fe79ac");
    private static final UUID TERM_ID = UUID.fromString("ad0fe121-4f17-4cb7-9e10-cfe3735844a3");
    private static final UUID ACTIVE_BRANCH_ID = UUID.fromString("ca841e79-10c3-492c-aaf8-3d3ee6e3cb4d");
    private static final UUID OTHER_BRANCH_ID = UUID.fromString("1774e771-7a13-496e-a83d-918e3ba44264");

    @Mock QuestionBankQuestionRepository questionRepository;
    @Mock QuestionBankVersionRepository versionRepository;
    @Mock QuestionBankTopicRepository topicRepository;
    @Mock QuestionBankDifficultyRepository difficultyRepository;
    @Mock CurriculumSchemeRevisionRepository curriculumRevisionRepository;
    @Mock CurriculumSchemeWeekRepository curriculumWeekRepository;
    @Mock CurriculumSchemeItemRepository curriculumItemRepository;
    @Mock CurriculumSchemeService curriculumSchemeService;
    @Mock SubjectRepository subjectRepository;
    @Mock ClassesRepository classesRepository;
    @Mock BranchRepository branchRepository;
    @Mock UserRepository userRepository;
    @Mock AssetRepository assetRepository;
    @Mock AssetService assetService;
    @Mock AssetValidator assetValidator;
    @Mock VirusScanner virusScanner;
    @Mock AuthorizationService authorizationService;
    @Mock AuthorizationEvaluator authorizationEvaluator;
    @Mock SecurityContextHelper securityContextHelper;
    @Spy QuestionBankContentValidator contentValidator = new QuestionBankContentValidator();
    @Mock AuditService auditService;
    @Mock JdbcTemplate jdbcTemplate;
    @Spy ObjectMapper objectMapper = JsonMapper.builder().build();

    @InjectMocks QuestionBankService service;

    @BeforeEach
    void setUpContext() {
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        when(securityContextHelper.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(USER_ID, ORGANIZATION_ID, "teacher@example.test"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("test-user", "n/a"));
        lenient().when(authorizationEvaluator.hasPermission(any(), anyString())).thenReturn(true);
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        com.empuci.school_mgt_system.security.BranchContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsQuestionSearchForSubjectOutsideTheAuthenticatedOrganization() {
        UUID foreignSubjectId = UUID.randomUUID();
        when(subjectRepository.findByIdAndOrganizationId(foreignSubjectId, ORGANIZATION_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.search(foreignSubjectId, null, null, null, null, null, PageRequest.of(0, 20)));
        verify(questionRepository, never()).searchVisible(
                any(), any(), any(), anyBoolean(), anyBoolean(), anyCollection(),
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                anyBoolean(), anyBoolean(), any(), any());
    }

    @Test
    void rejectsNewQuestionAssociationsToStandaloneTopics() {
        QuestionUpsertRequest request = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, BigDecimal.ONE,
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Question\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(UUID.randomUUID()), List.of(), QuestionShareScope.PRIVATE, null, false);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.create(request));
        verify(questionRepository, never()).saveAndFlush(any(QuestionBankQuestion.class));
    }

    @Test
    void deniesStandaloneTopicCreationAndArchivingEvenForLegacyManagers() {
        when(authorizationEvaluator.hasOrganizationPermission(any(), eq("QUESTION_BANK_TOPIC_MANAGE")))
                .thenReturn(true);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.createTopic(new QuestionTopicRequest("New topic", QuestionTopicKind.CUSTOM, null, null)));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.archiveTopic(UUID.randomUUID()));

        verify(topicRepository, never()).saveAndFlush(any(QuestionBankTopic.class));
        verify(topicRepository, never()).save(any(QuestionBankTopic.class));
    }

    @Test
    void deniesStandaloneTopicArchivingWithoutOrganizationPermission() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.archiveTopic(UUID.randomUUID()));
        verify(topicRepository, never()).save(any(QuestionBankTopic.class));
    }

    @Test
    void listsArchivedTopicsForHistoricalCompatibility() {
        QuestionBankTopic active = new QuestionBankTopic();
        active.setId(UUID.randomUUID());
        active.setOrganizationId(ORGANIZATION_ID);
        active.setName("Legacy active");
        active.setTopicKind(QuestionTopicKind.CUSTOM);
        QuestionBankTopic archived = new QuestionBankTopic();
        archived.setId(UUID.randomUUID());
        archived.setOrganizationId(ORGANIZATION_ID);
        archived.setName("Legacy archived");
        archived.setTopicKind(QuestionTopicKind.CURRICULUM);
        archived.setArchivedAt(Instant.now());
        when(topicRepository.findByOrganizationIdOrderByNameAsc(ORGANIZATION_ID))
                .thenReturn(List.of(active, archived));

        var result = service.topics(null);

        assertEquals(List.of("Legacy active", "Legacy archived"), result.stream().map(row -> row.name()).toList());
        assertFalse(result.getFirst().archived());
        assertTrue(result.getLast().archived());
    }

    @Test
    void filtersQuestionSearchByTheSelectedPublishedCurriculumRevision() {
        UUID revisionId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setSubjectId(SUBJECT_ID);
        revision.setClassId(UUID.randomUUID());
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), isNull(),
                eq("QUESTION_BANK_VIEW"), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(questionRepository.searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), eq(SUBJECT_ID), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(revisionId), isNull(), isNull(), eq(true), eq(true), eq("%"), any()))
                .thenReturn(Page.empty());
        when(versionRepository.findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(
                anyCollection(), eq(ORGANIZATION_ID))).thenReturn(List.of());

        service.search(SUBJECT_ID, null, null, null, null, revisionId, null, null,
                null, PageRequest.of(0, 20));

        verify(questionRepository).searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), eq(SUBJECT_ID), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(revisionId), isNull(), isNull(), eq(true), eq(true), eq("%"), any());
    }

    @Test
    void questionSearchAppliesAcademicSessionAndTermTogether() {
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), isNull(),
                eq("QUESTION_BANK_VIEW"), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(questionRepository.searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(SESSION_ID), eq(TERM_ID), isNull(), isNull(), isNull(),
                eq(true), eq(true), eq("%"), any()))
                .thenReturn(Page.empty());
        when(versionRepository.findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(
                anyCollection(), eq(ORGANIZATION_ID))).thenReturn(List.of());

        service.search(null, null, null, null, null, SESSION_ID, TERM_ID,
                null, null, null, null, PageRequest.of(0, 20));

        verify(questionRepository).searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(SESSION_ID), eq(TERM_ID), isNull(), isNull(), isNull(),
                eq(true), eq(true), eq("%"), any());
    }

    @Test
    void questionSearchRejectsTermWithoutAcademicSession() {
        assertThrows(IllegalArgumentException.class, () -> service.search(
                null, null, null, null, null, null, TERM_ID,
                null, null, null, null, PageRequest.of(0, 20)));
        verify(questionRepository, never()).searchVisible(
                any(), any(), any(), anyBoolean(), anyBoolean(), anyCollection(),
                any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), anyBoolean(), anyBoolean(), any(), any());
    }

    @Test
    void curriculumBlueprintFiltersOnlyApprovedQuestionsFromTheSelectedPublishedRevision() {
        UUID revisionId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setSubjectId(SUBJECT_ID);
        revision.setAcademicSessionId(SESSION_ID);
        revision.setTermId(TERM_ID);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));
        when(versionRepository.findApprovedCandidatesForPaperCurriculum(
                eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(revisionId), isNull(), isNull(), any()))
                .thenReturn(Page.empty());

        assertTrue(service.findApprovedVersionsForAssessment(
                SUBJECT_ID, null, List.of(), null, null, null, null,
                revisionId, null, null, SESSION_ID, TERM_ID).isEmpty());

        verify(versionRepository).findApprovedCandidatesForPaperCurriculum(
                eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(revisionId), isNull(), isNull(), any());
        verify(versionRepository, never()).findApprovedCandidatesForPaper(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void archivedLegacyTopicRemainsValidForAssessmentBlueprintFiltering() {
        UUID legacyTopicId = UUID.randomUUID();
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        QuestionBankTopic legacyTopic = new QuestionBankTopic();
        legacyTopic.setId(legacyTopicId);
        legacyTopic.setOrganizationId(ORGANIZATION_ID);
        legacyTopic.setName("Historical topic");
        legacyTopic.setTopicKind(QuestionTopicKind.CUSTOM);
        legacyTopic.setArchivedAt(Instant.now());
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(topicRepository.findByIdAndOrganizationId(legacyTopicId, ORGANIZATION_ID))
                .thenReturn(Optional.of(legacyTopic));
        when(versionRepository.findApprovedCandidatesForPaper(
                eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), isNull(), isNull(),
                isNull(), isNull(), any()))
                .thenReturn(Page.empty());

        assertTrue(service.findApprovedVersionsForAssessment(
                SUBJECT_ID, null, List.of(legacyTopicId), null, null, null, null).isEmpty());

        verify(versionRepository).findApprovedCandidatesForPaper(
                eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), isNull(), isNull(),
                isNull(), isNull(), any());
    }

    @Test
    void rejectsCurriculumBlueprintFromAnotherAssessmentTerm() {
        UUID revisionId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setSubjectId(SUBJECT_ID);
        revision.setAcademicSessionId(SESSION_ID);
        revision.setTermId(UUID.randomUUID());
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));

        assertThrows(IllegalArgumentException.class, () -> service.findApprovedVersionsForAssessment(
                SUBJECT_ID, null, List.of(), null, null, null, null,
                revisionId, null, null, SESSION_ID, TERM_ID));
        verify(versionRepository, never()).findApprovedCandidatesForPaperCurriculum(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsCurriculumBlueprintWithoutItsRevision() {
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        assertThrows(IllegalArgumentException.class, () -> service.findApprovedVersionsForAssessment(
                SUBJECT_ID, null, List.of(), null, null, null, null,
                null, UUID.randomUUID(), null));
        verify(versionRepository, never()).findApprovedCandidatesForPaperCurriculum(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void normalizesDifficultyFilterBeforeSearchingQuestions() {
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), isNull(),
                eq("QUESTION_BANK_VIEW"), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(questionRepository.searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), eq("medium"),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), eq(true), eq("%"), any()))
                .thenReturn(Page.empty());
        when(versionRepository.findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(
                anyCollection(), eq(ORGANIZATION_ID)))
                .thenReturn(List.of());

        service.search(null, null, null, " Medium ", null, null, PageRequest.of(0, 20));

        verify(questionRepository).searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), eq("medium"),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), eq(true), eq("%"), any());
    }

    @Test
    void normalizesSearchIntoNonNullCaseInsensitivePattern() {
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), isNull(),
                eq("QUESTION_BANK_VIEW"), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(questionRepository.searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), eq(false), eq("%biology%"), any()))
                .thenReturn(Page.empty());
        when(versionRepository.findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(
                anyCollection(), eq(ORGANIZATION_ID)))
                .thenReturn(List.of());

        service.search(null, null, null, null, null, " Biology ", PageRequest.of(0, 20));

        verify(questionRepository).searchVisible(
                eq(ORGANIZATION_ID), eq(USER_ID), isNull(), anyBoolean(), anyBoolean(),
                anyCollection(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), eq(false), eq("%biology%"), any());
    }

    @Test
    void importTemplatesOmitStandaloneTopicsAndIncludeCurriculumContext() throws Exception {
        List<String> expected = List.of(
                "questionType", "subjectId", "classId", "maxMarks", "difficulty", "promptJson",
                "optionsJson", "answerKeyJson", "markingRulesJson", "tagsJson", "mediaJson", "curriculumContextJson");

        assertEquals(String.join(",", expected) + "\r\n",
                new String(service.csvImportTemplate(), java.nio.charset.StandardCharsets.UTF_8));

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(service.excelImportTemplate()))) {
            var header = workbook.getSheetAt(0).getRow(0);
            assertEquals(expected.size(), header.getLastCellNum());
            for (int i = 0; i < expected.size(); i++) {
                assertEquals(expected.get(i), header.getCell(i).getStringCellValue());
            }
        }
    }

    @Test
    void previewsCsvRowsWithoutImportingAndBindsTimestamptzValuesAsOffsetDateTime() throws Exception {
        List<JdbcUpdateCall> updates = stubImportPreviewDependencies();
        String csv = new String(service.csvImportTemplate(), StandardCharsets.UTF_8)
                + csvRow(importRow("TRUE_FALSE", "CSV question"))
                + "\r\n"
                + csvRow(importRow("NOT_A_TYPE", "Invalid CSV question"))
                + "\r\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "questions.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        var preview = service.previewImport(file);

        assertEquals(1, preview.validRows());
        assertEquals(1, preview.invalidRows());
        assertTrue(preview.rows().get(0).valid());
        assertEquals("csv question", preview.rows().get(0).promptText());
        assertFalse(preview.rows().get(1).valid());
        assertTrue(preview.rows().get(1).errors().getFirst().contains("questionType"));
        assertPreviewTimestampParameters(updates);
        verify(questionRepository, never()).saveAndFlush(any(QuestionBankQuestion.class));
        verify(versionRepository, never()).saveAndFlush(any(QuestionBankVersion.class));
    }

    @Test
    void previewsXlsxRowsAndKeepsConfirmationSeparate() throws Exception {
        List<JdbcUpdateCall> updates = stubImportPreviewDependencies();
        MockMultipartFile file = xlsxImportFile();

        var preview = service.previewImport(file);

        assertEquals(1, preview.validRows());
        assertEquals(1, preview.invalidRows());
        assertTrue(preview.rows().get(0).valid());
        assertEquals("xlsx question", preview.rows().get(0).promptText());
        assertFalse(preview.rows().get(1).valid());
        assertTrue(preview.rows().get(1).errors().getFirst().contains("questionType"));
        assertPreviewTimestampParameters(updates);
        verify(questionRepository, never()).saveAndFlush(any(QuestionBankQuestion.class));
        verify(versionRepository, never()).saveAndFlush(any(QuestionBankVersion.class));
    }

    @Test
    void creatingPrivateQuestionCreatesApprovedPrivateUsableVersion() {
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(questionRepository.saveAndFlush(any(QuestionBankQuestion.class))).thenAnswer(invocation -> {
            QuestionBankQuestion question = invocation.getArgument(0);
            question.setId(QUESTION_ID);
            return question;
        });
        AtomicReference<QuestionBankVersion> savedVersion = new AtomicReference<>();
        when(versionRepository.saveAndFlush(any(QuestionBankVersion.class))).thenAnswer(invocation -> {
            QuestionBankVersion version = invocation.getArgument(0);
            version.setId(NEW_VERSION_ID);
            savedVersion.set(version);
            return version;
        });
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));

        QuestionUpsertRequest create = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("5.00"),
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Private?\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.PRIVATE, null, false);

        var response = service.create(create);

        assertEquals(QuestionShareScope.PRIVATE, response.shareScope());
        assertEquals(QuestionVersionStatus.APPROVED, response.versionStatus());
        assertEquals(QuestionVersionStatus.APPROVED, savedVersion.get().getStatus());
    }

    @Test
    void questionCurriculumContextMustMatchSelectedSessionAndTerm() {
        UUID classId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID weekId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        UUID mismatchedSessionId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setClassId(classId);
        revision.setSubjectId(SUBJECT_ID);
        revision.setAcademicSessionId(SESSION_ID);
        revision.setTermId(TERM_ID);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(classesRepository.findByIdAndOrganizationId(classId, ORGANIZATION_ID))
                .thenReturn(Optional.of(new com.empuci.school_mgt_system.modules.academic.entity.Classes()));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.CLASS, classId))
                .thenReturn(true);
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));

        QuestionUpsertRequest request = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, classId, new BigDecimal("1.00"),
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Context check\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.PRIVATE, null, false,
                new CurriculumQuestionContextRequest(revisionId, weekId, itemId, mismatchedSessionId, TERM_ID));

        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(questionRepository, never()).saveAndFlush(any(QuestionBankQuestion.class));
    }

    @Test
    void linkedQuestionVersionStoresSessionAndTermFromThePublishedRevision() {
        UUID classId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID weekId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setClassId(classId);
        revision.setSubjectId(SUBJECT_ID);
        revision.setAcademicSessionId(SESSION_ID);
        revision.setTermId(TERM_ID);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        CurriculumSchemeWeek week = new CurriculumSchemeWeek();
        week.setId(weekId);
        CurriculumSchemeItem item = new CurriculumSchemeItem();
        item.setId(itemId);
        item.setRevisionId(revisionId);
        item.setWeekId(weekId);
        item.setItemType(CurriculumItemType.TOPIC);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(classesRepository.findByIdAndOrganizationId(classId, ORGANIZATION_ID))
                .thenReturn(Optional.of(new com.empuci.school_mgt_system.modules.academic.entity.Classes()));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.CLASS, classId))
                .thenReturn(true);
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));
        when(curriculumWeekRepository.findByOrganizationIdAndRevisionIdOrderByWeekOrder(ORGANIZATION_ID, revisionId))
                .thenReturn(List.of(week));
        when(curriculumItemRepository.findByIdAndOrganizationId(itemId, ORGANIZATION_ID))
                .thenReturn(Optional.of(item));
        when(questionRepository.saveAndFlush(any(QuestionBankQuestion.class))).thenAnswer(invocation -> {
            QuestionBankQuestion question = invocation.getArgument(0);
            question.setId(QUESTION_ID);
            return question;
        });
        AtomicReference<QuestionBankVersion> savedVersion = new AtomicReference<>();
        when(versionRepository.saveAndFlush(any(QuestionBankVersion.class))).thenAnswer(invocation -> {
            QuestionBankVersion saved = invocation.getArgument(0);
            saved.setId(NEW_VERSION_ID);
            savedVersion.set(saved);
            return saved;
        });
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));

        QuestionUpsertRequest request = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, classId, new BigDecimal("1.00"),
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Linked context\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.PRIVATE, null, false,
                new CurriculumQuestionContextRequest(revisionId, weekId, itemId, SESSION_ID, TERM_ID));

        service.create(request);

        assertEquals(SESSION_ID, savedVersion.get().getAcademicSessionId());
        assertEquals(TERM_ID, savedVersion.get().getTermId());
        assertEquals(revisionId, savedVersion.get().getCurriculumSchemeRevisionId());
        assertEquals(weekId, savedVersion.get().getCurriculumWeekId());
        assertEquals(itemId, savedVersion.get().getCurriculumItemId());
    }

    @Test
    void rejectsCurriculumItemFromAnotherSchemeRevision() {
        UUID classId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID weekId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(ORGANIZATION_ID);
        revision.setClassId(classId);
        revision.setSubjectId(SUBJECT_ID);
        revision.setAcademicSessionId(SESSION_ID);
        revision.setTermId(TERM_ID);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        CurriculumSchemeWeek week = new CurriculumSchemeWeek();
        week.setId(weekId);
        CurriculumSchemeItem item = new CurriculumSchemeItem();
        item.setId(itemId);
        item.setRevisionId(UUID.randomUUID());
        item.setWeekId(weekId);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(classesRepository.findByIdAndOrganizationId(classId, ORGANIZATION_ID))
                .thenReturn(Optional.of(new com.empuci.school_mgt_system.modules.academic.entity.Classes()));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_CREATE", ResourceType.CLASS, classId))
                .thenReturn(true);
        when(curriculumRevisionRepository.findByIdAndOrganizationId(revisionId, ORGANIZATION_ID))
                .thenReturn(Optional.of(revision));
        when(curriculumWeekRepository.findByOrganizationIdAndRevisionIdOrderByWeekOrder(ORGANIZATION_ID, revisionId))
                .thenReturn(List.of(week));
        when(curriculumItemRepository.findByIdAndOrganizationId(itemId, ORGANIZATION_ID))
                .thenReturn(Optional.of(item));

        QuestionUpsertRequest request = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, classId, new BigDecimal("1.00"),
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Invalid item\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.PRIVATE, null, false,
                new CurriculumQuestionContextRequest(revisionId, weekId, itemId, SESSION_ID, TERM_ID));

        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(questionRepository, never()).saveAndFlush(any(QuestionBankQuestion.class));
    }

    @Test
    void privateApprovedQuestionCanBeSelectedByItsOwnerForAssessment() {
        QuestionBankQuestion question = question(
                QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion approved = approvedVersion(
                NEW_VERSION_ID, null, USER_ID, 1);
        approved.setRequestedShareScope(QuestionShareScope.PRIVATE);
        approved.setRequestedBranchId(null);
        approved.setSubjectId(SUBJECT_ID);

        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByIdAndOrganizationId(NEW_VERSION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(approved));

        assertEquals(NEW_VERSION_ID,
                service.requireApprovedVersionForAssessment(NEW_VERSION_ID, SUBJECT_ID, null).getId());
    }

    @Test
    void branchQuestionReadersCannotInspectVersionsSharedWithAnotherBranch() {
        UUID authorId = UUID.randomUUID();
        UUID activeBranchVersionId = UUID.randomUUID();
        UUID otherBranchVersionId = UUID.randomUUID();
        TenantContext.setUserId(USER_ID);
        TenantContext.setBranchRoles(java.util.Map.of(ACTIVE_BRANCH_ID, "TEACHER"));
        com.empuci.school_mgt_system.security.BranchContext.setBranchId(ACTIVE_BRANCH_ID);
        when(securityContextHelper.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(USER_ID, ORGANIZATION_ID, "reader@example.test"));
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), eq(ACTIVE_BRANCH_ID), anyString(), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));

        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setId(QUESTION_ID);
        question.setOrganizationId(ORGANIZATION_ID);
        question.setOwnerUserId(authorId);
        question.setCreatedBy(authorId);
        question.setShareScope(QuestionShareScope.BRANCH);
        question.setBranchId(ACTIVE_BRANCH_ID);
        QuestionBankVersion activeBranchVersion = approvedVersion(
                activeBranchVersionId, ACTIVE_BRANCH_ID, authorId, 3);
        QuestionBankVersion otherBranchVersion = approvedVersion(
                otherBranchVersionId, OTHER_BRANCH_ID, authorId, 2);

        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(activeBranchVersion, otherBranchVersion));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertEquals(activeBranchVersionId, service.get(QUESTION_ID).versionId());
        assertEquals(List.of(activeBranchVersionId),
                service.versions(QUESTION_ID).stream().map(response -> response.versionId()).toList());
    }

    @Test
    void organizationQuestionBankViewCanReadSharedQuestionsOutsideTheActiveBranch() {
        UUID authorId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        com.empuci.school_mgt_system.security.BranchContext.setBranchId(ACTIVE_BRANCH_ID);
        when(authorizationEvaluator.hasOrganizationPermission(any(), eq("QUESTION_BANK_VIEW"))).thenReturn(true);
        when(authorizationService.getAccessibleResourceIds(
                eq(USER_ID), eq(ORGANIZATION_ID), eq(ACTIVE_BRANCH_ID), anyString(), eq(ResourceType.QUESTION_BANK_QUESTION)))
                .thenReturn(new ResourceAccess(false, Set.of()));

        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setId(QUESTION_ID);
        question.setOrganizationId(ORGANIZATION_ID);
        question.setOwnerUserId(authorId);
        question.setCreatedBy(authorId);
        question.setShareScope(QuestionShareScope.BRANCH);
        question.setBranchId(OTHER_BRANCH_ID);
        QuestionBankVersion version = approvedVersion(versionId, OTHER_BRANCH_ID, authorId, 1);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(version));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertEquals(versionId, service.get(QUESTION_ID).versionId());
    }

    @Test
    void questionOwnersDoNotSeeAnswerKeysWithoutTheDedicatedPermission() {
        UUID versionId = UUID.randomUUID();
        QuestionBankQuestion question = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion version = approvedVersion(versionId, null, USER_ID, 1);
        version.setRequestedShareScope(QuestionShareScope.PRIVATE);
        version.setRequestedBranchId(null);
        version.setAnswerKeyJson("{\"value\":true}");
        when(authorizationEvaluator.hasPermission(any(), eq("QUESTION_BANK_ANSWER_KEY_VIEW"))).thenReturn(false);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(version));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertNull(service.get(QUESTION_ID).answerKey());
        assertNull(service.get(QUESTION_ID).markingRules());
    }

    @Test
    void ownerCanRestoreAnArchivedPrivateQuestion() {
        QuestionBankQuestion question = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        question.setArchivedAt(Instant.now());
        QuestionBankVersion version = approvedVersion(UUID.randomUUID(), null, USER_ID, 1);
        version.setStatus(QuestionVersionStatus.DRAFT);
        version.setRequestedShareScope(QuestionShareScope.PRIVATE);
        version.setRequestedBranchId(null);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(version));
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertFalse(service.restore(QUESTION_ID).archived());
        assertNull(question.getArchivedAt());
    }

    @Test
    void questionAuthorCannotApproveTheirOwnSubmission() {
        QuestionBankQuestion question = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion submitted = approvedVersion(UUID.randomUUID(), null, USER_ID, 1);
        submitted.setStatus(QuestionVersionStatus.SUBMITTED);
        submitted.setRequestedShareScope(QuestionShareScope.ORGANIZATION);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByIdAndQuestionIdAndOrganizationId(
                submitted.getId(), QUESTION_ID, ORGANIZATION_ID)).thenReturn(Optional.of(submitted));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.approve(QUESTION_ID, submitted.getId()));
        assertEquals(QuestionVersionStatus.SUBMITTED, submitted.getStatus());
        verify(auditService, never()).record(any(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void submitRecordsTheActualSubmitterAndTimestampSeparatelyFromTheAuthor() {
        UUID authorId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        com.empuci.school_mgt_system.security.BranchContext.setBranchId(ACTIVE_BRANCH_ID);
        QuestionBankQuestion question = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion draft = approvedVersion(versionId, ACTIVE_BRANCH_ID, authorId, 1);
        draft.setStatus(QuestionVersionStatus.DRAFT);
        draft.setRequestedShareScope(QuestionShareScope.BRANCH);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByIdAndQuestionIdAndOrganizationId(versionId, QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(draft));
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        var response = service.submit(QUESTION_ID, versionId);

        assertEquals(authorId, response.versionAuthorId());
        assertEquals(USER_ID, response.submittedBy());
        assertNotNull(response.submittedAt());
        assertEquals(QuestionVersionStatus.SUBMITTED, response.versionStatus());
        assertNull(draft.getReviewedBy());
        assertNull(draft.getReviewedAt());
    }

    @Test
    void authorizedOrganizationReviewerApprovesAndPublishesTheSubmittedVersion() {
        UUID authorId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        QuestionBankQuestion question = question(QUESTION_ID, authorId, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion submitted = approvedVersion(versionId, null, authorId, 1);
        submitted.setStatus(QuestionVersionStatus.SUBMITTED);
        submitted.setRequestedShareScope(QuestionShareScope.ORGANIZATION);
        submitted.setRequestedBranchId(null);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByIdAndQuestionIdAndOrganizationId(versionId, QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(submitted));
        when(authorizationEvaluator.hasOrganizationPermission(any(), eq("QUESTION_BANK_APPROVE"))).thenReturn(true);
        when(authorizationService.getAccessibleResourceIds(
                any(UUID.class), any(UUID.class), isNull(), anyString(), any(ResourceType.class)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertEquals(QuestionVersionStatus.APPROVED, service.approve(QUESTION_ID, versionId).versionStatus());
        assertEquals(QuestionShareScope.ORGANIZATION, question.getShareScope());
        assertEquals(USER_ID, submitted.getReviewedBy());
        assertNotNull(submitted.getReviewedAt());
        verify(questionRepository).save(question);
        verify(versionRepository).save(submitted);
    }

    @Test
    void rejectionRecordsTheReasonWithoutChangingTheCurrentlySharedQuestion() {
        UUID authorId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        QuestionBankQuestion question = question(QUESTION_ID, authorId, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion submitted = approvedVersion(versionId, null, authorId, 1);
        submitted.setStatus(QuestionVersionStatus.SUBMITTED);
        submitted.setRequestedShareScope(QuestionShareScope.ORGANIZATION);
        submitted.setRequestedBranchId(null);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByIdAndQuestionIdAndOrganizationId(versionId, QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(submitted));
        when(authorizationEvaluator.hasOrganizationPermission(any(), eq("QUESTION_BANK_REJECT"))).thenReturn(true);
        when(authorizationService.getAccessibleResourceIds(
                any(UUID.class), any(UUID.class), isNull(), anyString(), any(ResourceType.class)))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        doReturn(List.of()).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        assertEquals(QuestionVersionStatus.REJECTED,
                service.reject(QUESTION_ID, versionId, new QuestionReviewRequest("Needs a clearer prompt."))
                        .versionStatus());
        assertEquals("Needs a clearer prompt.", submitted.getReviewNote());
        assertEquals(QuestionShareScope.PRIVATE, question.getShareScope());
        verify(questionRepository, never()).save(question);
    }

    @Test
    void importConfirmationRequiresAnExplicitSeparateDecisionForAVisibleDuplicate() throws Exception {
        UUID batchId = UUID.randomUUID();
        QuestionUpsertRequest request = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("5.00"),
                null,
                json("""
                        {"format":"assessment-richtext-v1","blocks":[{"type":"paragraph","text":"Duplicate question"}]}
                        """),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.PRIVATE, null, false);
        QuestionBankContentValidator.ValidatedContent content =
                new QuestionBankContentValidator().validate(request);
        String payload = objectMapper.writeValueAsString(request);
        when(jdbcTemplate.query(contains("FOR UPDATE"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> mapBatchRow(invocation, batchId));
        when(jdbcTemplate.query(contains("SELECT row_number"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> mapImportRow(invocation, payload));

        QuestionBankVersion duplicate = new QuestionBankVersion();
        duplicate.setQuestionId(QUESTION_ID);
        duplicate.setVersionNumber(1);
        duplicate.setStatus(QuestionVersionStatus.APPROVED);
        duplicate.setPromptHash(content.promptHash());
        duplicate.setPromptText(content.promptText());
        when(versionRepository.findByOrganizationIdAndSubjectIdAndClassIdAndQuestionTypeAndStatusInOrderByCreatedAtDesc(
                eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), eq(QuestionType.TRUE_FALSE),
                eq(List.of(QuestionVersionStatus.APPROVED)), any()))
                .thenReturn(List.of(duplicate));
        QuestionBankQuestion existing = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        when(questionRepository.findByIdInAndOrganizationId(List.of(QUESTION_ID), ORGANIZATION_ID))
                .thenReturn(List.of(existing));

        assertThrows(com.empuci.school_mgt_system.common.exception.ConflictException.class,
                () -> service.confirmImport(batchId, new QuestionImportConfirmRequest(List.of(
                        new QuestionImportConfirmRequest.RowDecision(2, QuestionImportDecision.CREATE)))));
        verify(questionRepository, never()).saveAndFlush(any());
        verify(auditService, never()).record(any(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void sharedRevisionCannotBeDirectlyPublished() {
        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setId(QUESTION_ID);
        question.setOrganizationId(ORGANIZATION_ID);
        question.setOwnerUserId(USER_ID);
        question.setCreatedBy(USER_ID);
        question.setShareScope(QuestionShareScope.ORGANIZATION);

        QuestionBankVersion approved = new QuestionBankVersion();
        approved.setId(PREVIOUS_VERSION_ID);
        approved.setOrganizationId(ORGANIZATION_ID);
        approved.setQuestionId(QUESTION_ID);
        approved.setVersionNumber(1);
        approved.setStatus(QuestionVersionStatus.APPROVED);
        approved.setCreatedBy(USER_ID);

        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(approved));

        QuestionUpsertRequest edit = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("5.00"),
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Updated\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(), List.of(), QuestionShareScope.ORGANIZATION, null, true);

        assertThrows(com.empuci.school_mgt_system.common.exception.ConflictException.class,
                () -> service.createVersion(QUESTION_ID, edit));
        verify(versionRepository, never()).saveAndFlush(any());
        verify(auditService, never()).record(any(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void refusesChangesToExistingStandaloneTopicAssociationsOnRevision() {
        QuestionBankQuestion question = question(QUESTION_ID, USER_ID, QuestionShareScope.PRIVATE, null);
        QuestionBankVersion approved = new QuestionBankVersion();
        approved.setId(PREVIOUS_VERSION_ID);
        approved.setOrganizationId(ORGANIZATION_ID);
        approved.setQuestionId(QUESTION_ID);
        approved.setVersionNumber(1);
        approved.setStatus(QuestionVersionStatus.APPROVED);
        UUID existingTopicId = UUID.randomUUID();
        UUID requestedTopicId = UUID.randomUUID();
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(approved));
        doReturn(List.of(existingTopicId)).when(jdbcTemplate)
                .queryForList(contains("FROM question_bank_version_topics"), eq(UUID.class), any(Object[].class));

        QuestionUpsertRequest edit = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, BigDecimal.ONE,
                null, json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Updated\"}]}"),
                json("[]"), json("{\"value\":true}"), json("{}"),
                Set.of(), Set.of(requestedTopicId), List.of(), QuestionShareScope.PRIVATE, null, false);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.createVersion(QUESTION_ID, edit));
        verify(versionRepository, never()).saveAndFlush(any(QuestionBankVersion.class));
    }

    @Test
    void editingAnApprovedPrivateQuestionCreatesANewImmutableApprovedVersion() {
        AtomicReference<QuestionBankVersion> savedVersion = new AtomicReference<>();
        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setId(QUESTION_ID);
        question.setOrganizationId(ORGANIZATION_ID);
        question.setOwnerUserId(USER_ID);
        question.setCreatedBy(USER_ID);
        question.setShareScope(QuestionShareScope.PRIVATE);

        QuestionBankVersion approved = new QuestionBankVersion();
        approved.setId(PREVIOUS_VERSION_ID);
        approved.setOrganizationId(ORGANIZATION_ID);
        approved.setQuestionId(QUESTION_ID);
        approved.setVersionNumber(4);
        approved.setStatus(QuestionVersionStatus.APPROVED);
        approved.setCreatedBy(USER_ID);
        UUID legacyTopicId = UUID.randomUUID();

        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(questionRepository.findByIdAndOrganizationId(QUESTION_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(question));
        when(versionRepository.findByQuestionIdOrderByVersionNumberDesc(QUESTION_ID))
                .thenReturn(List.of(approved));
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_UPDATE", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));
        when(versionRepository.saveAndFlush(any(QuestionBankVersion.class))).thenAnswer(invocation -> {
            QuestionBankVersion version = invocation.getArgument(0);
            version.setId(NEW_VERSION_ID);
            savedVersion.set(version);
            return version;
        });
        doReturn(List.of(legacyTopicId)).when(jdbcTemplate)
                .queryForList(anyString(), eq(UUID.class), any(Object[].class));
        doReturn(List.of()).when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), any(Object[].class));

        QuestionUpsertRequest edit = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("5.00"),
                null,
                json("""
                        {"format":"assessment-richtext-v1","blocks":[{"type":"paragraph","text":"Updated question"}]}
                        """),
                json("[]"),
                json("{\"value\":true}"),
                json("{}"),
                Set.of("science"), Set.of(legacyTopicId), List.of(), QuestionShareScope.PRIVATE, null, false);

        var response = service.createVersion(QUESTION_ID, edit);

        assertEquals(5, response.versionNumber());
        assertEquals(NEW_VERSION_ID, response.versionId());
        assertEquals(PREVIOUS_VERSION_ID, savedVersion.get().getPreviousVersionId());
        assertEquals(QuestionVersionStatus.APPROVED, savedVersion.get().getStatus());
        assertEquals(QuestionVersionStatus.APPROVED, approved.getStatus());
        assertEquals(QuestionShareScope.PRIVATE, question.getShareScope());
        verify(auditService).record(any(User.class), any(), eq("QUESTION_VERSION_CREATED"),
                eq("QUESTION_BANK_VERSION"), eq(NEW_VERSION_ID), contains("version=5"));
        verify(jdbcTemplate).update(contains("INSERT INTO question_bank_version_topics"),
                eq(ORGANIZATION_ID), eq(NEW_VERSION_ID), eq(legacyTopicId));
    }

    private static tools.jackson.databind.JsonNode json(String text) {
        try {
            return JsonMapper.builder().build().readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private List<JdbcUpdateCall> stubImportPreviewDependencies() {
        ReflectionTestUtils.setField(service, "importMaxFileBytes", 10L * 1024 * 1024);
        Subject subject = new Subject();
        subject.setId(SUBJECT_ID);
        when(subjectRepository.findByIdAndOrganizationId(SUBJECT_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(subject));
        when(authorizationService.hasResourceAccess(
                USER_ID, ORGANIZATION_ID, null, "QUESTION_BANK_IMPORT", ResourceType.SUBJECT, SUBJECT_ID))
                .thenReturn(true);
        when(versionRepository
                .findByOrganizationIdAndSubjectIdAndClassIdAndQuestionTypeAndStatusInOrderByCreatedAtDesc(
                        eq(ORGANIZATION_ID), eq(SUBJECT_ID), isNull(), eq(QuestionType.TRUE_FALSE),
                        eq(List.of(QuestionVersionStatus.APPROVED)), any(PageRequest.class)))
                .thenReturn(List.of());
        when(assetValidator.validate(anyString(), any(byte[].class),
                eq(com.empuci.school_mgt_system.modules.media.enums.AssetCategory.IMPORT_FILE), anyLong()))
                .thenAnswer(invocation -> new com.empuci.school_mgt_system.modules.media.service.AssetValidator()
                        .validate(invocation.getArgument(0), invocation.getArgument(1),
                                invocation.getArgument(2), invocation.getArgument(3)));
        when(userRepository.findByIdAndOrganizationId(USER_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new User()));

        List<JdbcUpdateCall> updates = new ArrayList<>();
        doAnswer(invocation -> {
            Object[] arguments = invocation.getArguments();
            updates.add(new JdbcUpdateCall(
                    invocation.getArgument(0),
                    java.util.Arrays.copyOfRange(arguments, 1, arguments.length)));
            return 1;
        }).when(jdbcTemplate).update(anyString(), any(Object[].class));
        return updates;
    }

    private static List<String> importRow(String questionType, String promptText) {
        return List.of(
                questionType,
                SUBJECT_ID.toString(),
                "",
                "2",
                "",
                "{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\""
                        + promptText + "\"}]}",
                "[]",
                "{\"value\":true}",
                "{}",
                "[]",
                "[]",
                "");
    }

    private static String csvRow(List<String> values) {
        return values.stream()
                .map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                .collect(java.util.stream.Collectors.joining(","));
    }

    private MockMultipartFile xlsxImportFile() throws Exception {
        byte[] template = service.excelImportTemplate();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(template))) {
            var sheet = workbook.getSheetAt(0);
            writeImportRow(sheet.createRow(1), importRow("TRUE_FALSE", "XLSX question"));
            writeImportRow(sheet.createRow(2), importRow("NOT_A_TYPE", "Invalid XLSX question"));
            workbook.write(output);
        }
        return new MockMultipartFile(
                "file", "questions.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
    }

    private static void writeImportRow(org.apache.poi.ss.usermodel.Row row, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            row.createCell(i).setCellValue(values.get(i));
        }
    }

    private static void assertPreviewTimestampParameters(List<JdbcUpdateCall> updates) {
        JdbcUpdateCall cleanup = updates.stream()
                .filter(call -> call.sql().contains("DELETE FROM question_bank_import_batches"))
                .findFirst().orElseThrow();
        assertEquals(ORGANIZATION_ID, cleanup.parameters()[0]);
        assertInstanceOf(OffsetDateTime.class, cleanup.parameters()[1]);
        assertEquals(ZoneOffset.UTC, ((OffsetDateTime) cleanup.parameters()[1]).getOffset());

        JdbcUpdateCall batch = updates.stream()
                .filter(call -> call.sql().contains("INSERT INTO question_bank_import_batches"))
                .findFirst().orElseThrow();
        assertInstanceOf(OffsetDateTime.class, batch.parameters()[6]);
        assertInstanceOf(OffsetDateTime.class, batch.parameters()[7]);
        assertEquals(ZoneOffset.UTC, ((OffsetDateTime) batch.parameters()[6]).getOffset());
        assertEquals(ZoneOffset.UTC, ((OffsetDateTime) batch.parameters()[7]).getOffset());
        assertTrue(updates.stream().anyMatch(call -> call.sql().contains("INSERT INTO question_bank_import_rows")));
    }

    private static QuestionBankVersion approvedVersion(
            UUID versionId, UUID branchId, UUID authorId, int versionNumber) {
        QuestionBankVersion version = new QuestionBankVersion();
        version.setId(versionId);
        version.setOrganizationId(ORGANIZATION_ID);
        version.setQuestionId(QUESTION_ID);
        version.setVersionNumber(versionNumber);
        version.setQuestionType(QuestionType.TRUE_FALSE);
        version.setSubjectId(SUBJECT_ID);
        version.setMaxMarks(new BigDecimal("5.00"));
        version.setPromptJson("""
                {"format":"assessment-richtext-v1","blocks":[{"type":"paragraph","text":"Question"}]}
                """);
        version.setOptionsJson("[]");
        version.setMarkingRulesJson("{}");
        version.setTagsJson("[]");
        version.setTagsText("");
        version.setPromptText("question");
        version.setPromptHash("hash");
        version.setStatus(QuestionVersionStatus.APPROVED);
        version.setRequestedShareScope(QuestionShareScope.BRANCH);
        version.setRequestedBranchId(branchId);
        version.setCreatedBy(authorId);
        return version;
    }

    private static QuestionBankQuestion question(
            UUID id, UUID ownerId, QuestionShareScope scope, UUID branchId) {
        QuestionBankQuestion question = new QuestionBankQuestion();
        question.setId(id);
        question.setOrganizationId(ORGANIZATION_ID);
        question.setOwnerUserId(ownerId);
        question.setCreatedBy(ownerId);
        question.setShareScope(scope);
        question.setBranchId(branchId);
        return question;
    }

    @SuppressWarnings("unchecked")
    private static List<?> mapBatchRow(
            org.mockito.invocation.InvocationOnMock invocation, UUID batchId) throws Exception {
        assertTrue(invocation.<String>getArgument(0).contains("FROM question_bank_import_batches"));
        ResultSet row = mock(ResultSet.class);
        when(row.getObject("id", UUID.class)).thenReturn(batchId);
        when(row.getString("file_sha256")).thenReturn("file-hash");
        when(row.getString("status")).thenReturn("PREVIEWED");
        when(row.getTimestamp("expires_at")).thenReturn(Timestamp.from(Instant.now().plus(Duration.ofHours(1))));
        RowMapper<Object> mapper = invocation.getArgument(1);
        return List.of(mapper.mapRow(row, 0));
    }

    private static List<?> mapImportRow(
            org.mockito.invocation.InvocationOnMock invocation, String payload) throws Exception {
        assertTrue(invocation.<String>getArgument(0).contains("FROM question_bank_import_rows"));
        ResultSet row = mock(ResultSet.class);
        when(row.getInt("row_number")).thenReturn(2);
        when(row.getString("payload_json")).thenReturn(payload);
        when(row.getString("errors_json")).thenReturn("[]");
        when(row.getString("duplicate_candidates_json")).thenReturn("[]");
        when(row.getString("status")).thenReturn("VALID");
        RowMapper<Object> mapper = invocation.getArgument(1);
        return List.of(mapper.mapRow(row, 0));
    }
}
