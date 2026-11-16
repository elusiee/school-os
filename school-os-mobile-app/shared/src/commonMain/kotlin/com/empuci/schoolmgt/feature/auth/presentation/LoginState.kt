package com.empuci.schoolmgt.feature.auth.presentation


data class LoginState(

    val schoolSlug: String = "",

    val email: String = "",

    val password: String = "",


    val isLoading: Boolean = false,


    val errorMessage: String? = null,


    val isSuccess: Boolean = false

)