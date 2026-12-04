package com.empuci.schoolmgt.feature.profile.data
import kotlinx.serialization.Serializable

@Serializable data class TenantExportDto(val id:String?=null,val status:String?=null,val kind:String?=null,val fileName:String?=null,val sizeBytes:Long?=null,val failureReason:String?=null,val createdAt:String?=null,val readyAt:String?=null,val expiresAt:String?=null,val downloadable:Boolean=false)
@Serializable data class TenantDeletionRequest(val confirmSlug:String,val reason:String?=null,val password:String,val code:String?=null)
@Serializable data class RecaptchaSettingsDto(val platformEnabled:Boolean=false,val schoolEnabled:Boolean=false,val active:Boolean=false)
@Serializable data class RecaptchaUpdateRequest(val recaptchaEnabled:Boolean)
