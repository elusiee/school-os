package com.empuci.schoolmgt.feature.auth.domain


interface AuthRepository {


    suspend fun login(

        schoolSlug:String,

        email:String,

        password:String,
        recaptchaToken: String? = null

    ):Result<Unit>


    suspend fun logout()

}