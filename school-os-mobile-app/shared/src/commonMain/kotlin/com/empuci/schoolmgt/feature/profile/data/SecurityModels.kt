package com.empuci.schoolmgt.feature.profile.data
import kotlinx.serialization.Serializable

@Serializable data class TwoFactorStatusDto(val enabled:Boolean=false,val pendingEnrollment:Boolean=false,val enabledAt:String?=null,val recoveryCodesRemaining:Int=0,val enrollmentRequired:Boolean=false)
@Serializable data class TwoFactorSetupDto(val secret:String?=null,val otpauthUri:String?=null,val issuer:String?=null,val account:String?=null,val expiresIn:Long=0)
@Serializable data class TwoFactorRecoveryCodesDto(val recoveryCodes:List<String> = emptyList())
@Serializable data class TwoFactorCodeRequest(val code:String)
@Serializable data class TwoFactorDisableRequest(val password:String,val code:String)
@Serializable data class ChangePasswordRequest(val currentPassword:String,val newPassword:String)
