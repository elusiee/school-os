package com.empuci.schoolmgt.core.security


interface TokenStorage {


    suspend fun saveAccessToken(
        token: String
    )


    suspend fun saveRefreshToken(
        token: String
    )


    suspend fun getAccessToken(): String?


    suspend fun getRefreshToken(): String?


    suspend fun clear()

}