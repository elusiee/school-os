package com.empuci.schoolmgt.feature.auth.data.model


import kotlinx.serialization.Serializable


@Serializable
data class LoginRequest(

    val email:String,

    val password:String,
    val recaptchaToken: String? = null

)