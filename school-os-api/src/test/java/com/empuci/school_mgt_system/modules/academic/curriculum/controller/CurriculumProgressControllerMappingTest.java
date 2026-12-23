package com.empuci.school_mgt_system.modules.academic.curriculum.controller;

import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumTeachingSectionResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumProgressResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumProgressUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CurriculumProgressControllerMappingTest {

    @Mock
    private CurriculumProgressService progressService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                new CurriculumProgressController(progressService)).build();
    }

    @Test
    void exposesTeachingSectionsAtTheFrontendApiPath() throws Exception {
        UUID schemeId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        when(progressService.getTeachingSections(schemeId))
                .thenReturn(List.of(new CurriculumTeachingSectionResponse(sectionId, "Section A")));

        mockMvc.perform(get("/curriculum/schemes/{schemeId}/sections", schemeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(sectionId.toString()))
                .andExpect(jsonPath("$[0].name").value("Section A"));

        verify(progressService).getTeachingSections(schemeId);
    }

    @Test
    void exposesProgressAtTheFrontendApiPath() throws Exception {
        UUID schemeId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        when(progressService.getProgress(schemeId, sectionId)).thenReturn(List.of());

        mockMvc.perform(get(
                        "/curriculum/schemes/{schemeId}/sections/{sectionId}/progress",
                        schemeId, sectionId))
                .andExpect(status().isOk());

        verify(progressService).getProgress(schemeId, sectionId);
    }

    @Test
    void exposesProgressUpdatesAtTheFrontendApiPath() throws Exception {
        UUID schemeId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        CurriculumProgressUpdateRequest request = new CurriculumProgressUpdateRequest(
                CurriculumProgressStatus.IN_PROGRESS, 0L, "Started");
        when(progressService.updateProgress(eq(schemeId), eq(sectionId), eq(itemId), any()))
                .thenReturn(new CurriculumProgressResponse(
                        itemId, sectionId, CurriculumProgressStatus.IN_PROGRESS, "Started",
                        1L, null, null));

        mockMvc.perform(put(
                        "/curriculum/schemes/{schemeId}/sections/{sectionId}/items/{itemId}/progress",
                        schemeId, sectionId, itemId)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"status":"IN_PROGRESS","expectedVersion":0,"note":"Started"}
                                """))
                .andExpect(status().isOk());

        verify(progressService).updateProgress(schemeId, sectionId, itemId, request);
    }

    @Test
    void exposesProgressHistoryAtTheFrontendApiPath() throws Exception {
        UUID schemeId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        when(progressService.getHistory(schemeId, sectionId, itemId)).thenReturn(List.of());

        mockMvc.perform(get(
                        "/curriculum/schemes/{schemeId}/sections/{sectionId}/items/{itemId}/history",
                        schemeId, sectionId, itemId))
                .andExpect(status().isOk());

        verify(progressService).getHistory(schemeId, sectionId, itemId);
    }
}
