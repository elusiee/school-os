package com.empuci.school_mgt_system.modules.media;

import com.empuci.school_mgt_system.modules.media.archive.ImportArchiveInterceptor;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ImportArchiveInterceptorTest {

    private AssetService assets;
    private ImportArchiveInterceptor interceptor;
    private final MockMultipartFile sheet =
            new MockMultipartFile("file", "scores.xlsx", "application/octet-stream", new byte[]{'P', 'K', 3, 4, 0});

    @BeforeEach
    void setUp() {
        assets = mock(AssetService.class);
        interceptor = new ImportArchiveInterceptor(assets);
        ReflectionTestUtils.setField(interceptor, "enabled", true);
    }

    private MockMultipartHttpServletRequest upload(String uri) {
        MockMultipartHttpServletRequest request = new MockMultipartHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI(uri);
        request.addFile(sheet);
        return request;
    }

    private MockHttpServletResponse response(int status) {
        MockHttpServletResponse r = new MockHttpServletResponse();
        r.setStatus(status);
        return r;
    }

    @Test
    void successfulScoreUploadIsArchivedWithALabel() {
        interceptor.afterCompletion(upload("/greenfield/api/v1/grading/scores/upload"), response(200), new Object(), null);

        verify(assets).archiveImport(eq(sheet), eq("Score upload"), any());
    }

    @Test
    void subjectUploadAndStudentImportGetTheirOwnLabels() {
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/subject/upload"), response(200), new Object(), null);
        interceptor.afterCompletion(upload("/s/api/v1/students/upload/bulk"), response(200), new Object(), null);

        verify(assets).archiveImport(eq(sheet), eq("Subject score upload"), any());
        verify(assets).archiveImport(eq(sheet), eq("Student import"), any());
    }

    @Test
    void failedOrRejectedRequestsAreNeverArchived() {
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/upload"), response(400), new Object(), null);
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/upload"), response(403), new Object(), null);
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/upload"), response(500), new Object(), null);
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/upload"), response(200), new Object(), new RuntimeException("boom"));

        verifyNoInteractions(assets);
    }

    @Test
    void requestsWithoutAFileOrNotMultipartAreIgnored() {
        MockHttpServletRequest plain = new MockHttpServletRequest("POST", "/s/api/v1/grading/scores/upload");
        interceptor.afterCompletion(plain, response(200), new Object(), null);

        verifyNoInteractions(assets);
    }

    @Test
    void anArchiveFailureNeverReachesTheCaller() {
        doThrow(new IllegalStateException("storage down")).when(assets).archiveImport(any(), any(), any());

        assertDoesNotThrow(() ->
                interceptor.afterCompletion(upload("/s/api/v1/students/upload/bulk"), response(200), new Object(), null));
    }

    @Test
    void theActiveBranchHeaderIsPassedAlong() {
        UUID branch = UUID.randomUUID();
        MockMultipartHttpServletRequest request = upload("/s/api/v1/grading/scores/upload");
        request.addHeader("X-Active-Branch", branch.toString());

        interceptor.afterCompletion(request, response(200), new Object(), null);

        verify(assets).archiveImport(eq(sheet), eq("Score upload"), eq(branch));
    }

    @Test
    void canBeSwitchedOff() {
        ReflectionTestUtils.setField(interceptor, "enabled", false);
        interceptor.afterCompletion(upload("/s/api/v1/grading/scores/upload"), response(200), new Object(), null);

        verifyNoInteractions(assets);
    }
}
