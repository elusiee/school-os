package com.empuci.schoolmgt.feature.assessmentscheduling.data

import com.empuci.schoolmgt.feature.gate.data.StudentIdCardConfigDto
import kotlinx.serialization.Serializable

@Serializable data class ClassSectionRefDto(val id:String?=null,val name:String?=null)
@Serializable data class AssessmentSummaryDto(val id:String?=null,val name:String?=null,val assessmentType:String?=null,val description:String?=null,val academicSessionId:String?=null,val academicSessionName:String?=null,val termId:String?=null,val termName:String?=null,val startDate:String?=null,val endDate:String?=null,val isActive:Boolean?=null,val activeVersionId:String?=null,val draftVersionId:String?=null,val versionCount:Int?=null,val classSections:List<ClassSectionRefDto> = emptyList())
@Serializable data class CreateAssessmentRequest(val name:String,val assessmentType:String,val description:String?=null,val academicSessionId:String,val termId:String,val startDate:String,val endDate:String,val classSectionIds:List<String> = emptyList())
@Serializable data class UpdateAssessmentRequest(val name:String?=null,val assessmentType:String?=null,val description:String?=null,val startDate:String?=null,val endDate:String?=null,val classSectionIds:List<String>?=null,val isActive:Boolean?=null)

@Serializable data class VersionDto(val id:String?=null,val versionNumber:Int?=null,val status:String?=null,val sessionCount:Int?=null,val publishedAt:String?=null)
@Serializable data class VersionDetailDto(val version: VersionDto?=null, val sessions: List<SessionDto> = emptyList())
@Serializable data class SessionDto(val id:String?=null,val subjectId:String?=null,val subjectName:String?=null,val assessmentDate:String?=null,val startTime:String?=null,val endTime:String?=null,val venueId:String?=null,val venueName:String?=null,val status:String?=null,val notes:String?=null,val classSections:List<ClassSectionRefDto> = emptyList(), val candidateCount:Long?=null)
@Serializable data class SessionRequest(val subjectId:String,val assessmentDate:String,val startTime:String,val endTime:String,val venueId:String?=null,val classSectionIds:List<String> = emptyList(), val notes:String?=null)
@Serializable data class CandidateDto(val id:String?=null,val studentProfileId:String?=null,val admissionNumber:String?=null,val firstName:String?=null,val lastName:String?=null,val source:String?=null,val included:Boolean?=null){ val name get() = listOfNotNull(firstName,lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" } }
@Serializable data class CandidateRequest(val studentProfileId:String,val included:Boolean = true)
@Serializable data class InvigilatorDto(val id:String?=null,val userId:String?=null,val name:String?=null,val role:String?=null)
@Serializable data class InvigilatorRequest(val userId:String,val role:String?="PRIMARY")
@Serializable data class ChangeDto(val id:String?=null,val changeType:String?=null,val details:String?=null,val actorName:String?=null,val createdAt:String?=null)

@Serializable
data class AssessmentIdentityPreviewRequest(val studentCardToken: String)

@Serializable
data class AssessmentIdentityPreviewDto(
    val candidateId: String,
    val studentProfileId: String,
    val studentName: String,
    val admissionNumber: String,
    val className: String? = null,
    val armName: String? = null,
    val branchName: String? = null,
    val studentStatus: String? = null,
    val profilePhotoAvailable: Boolean = false,
    val assessmentName: String,
    val examinationType: String? = null,
    val academicSessionName: String? = null,
    val termName: String? = null,
    val sittingDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val venueName: String? = null,
    val deviceName: String? = null,
    val deviceCode: String? = null,
    val seatLabel: String? = null,
    val idCard: AssessmentIdentityCardDto? = null,
)

@Serializable
data class AssessmentIdentityCardDto(
    val cardVersion: Int = 0,
    val studentName: String? = null,
    val admissionNumber: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val schoolName: String? = null,
    val schoolLogoAssetId: String? = null,
    val config: StudentIdCardConfigDto? = null,
)

@Serializable
data class AssessmentIdentityRejectRequest(val candidateId: String)

@Serializable
data class AssessmentCandidateCheckInRequest(
    val studentCardToken: String,
    val visualConfirmed: Boolean,
)
