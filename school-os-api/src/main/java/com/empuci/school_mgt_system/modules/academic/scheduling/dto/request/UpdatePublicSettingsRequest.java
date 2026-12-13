package com.empuci.school_mgt_system.modules.academic.scheduling.dto.request;

public record UpdatePublicSettingsRequest(
        Boolean publicTimetableEnabled,
        Boolean publicShowTeacherNames,
        Boolean publicShowRoomNames,
        Boolean publicTimetableSearchEngineIndexing,
        Boolean publicAssessmentsEnabled,
        Boolean publicAssessmentsShowInvigilatorNames,
        Boolean publicAssessmentsShowVenues,
        Boolean publicAssessmentsSearchEngineIndexing,
        Boolean publicFormsEnabled
) {
}
