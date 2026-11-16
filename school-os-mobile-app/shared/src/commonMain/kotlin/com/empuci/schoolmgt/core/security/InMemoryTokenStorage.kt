package com.empuci.schoolmgt.core.security


class InMemoryTokenStorage : TokenStorage {


    private var accessToken: String? = null

    private var refreshToken: String? = null



    override suspend fun saveAccessToken(
        token: String
    ) {

        accessToken = token

    }



    override suspend fun saveRefreshToken(
        token: String
    ) {

        refreshToken = token

    }



    override suspend fun getAccessToken(): String? {

        return accessToken

    }



    override suspend fun getRefreshToken(): String? {

        return refreshToken

    }



    override suspend fun clear() {

        accessToken = null

        refreshToken = null

    }


}