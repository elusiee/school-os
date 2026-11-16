package com.empuci.schoolmgt

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform