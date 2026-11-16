package com.empuci.schoolmgt.di

import com.empuci.schoolmgt.core.security.SessionStore
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools // <- Import this

fun initKoin(sessionStore: SessionStore) {

    // Avoid restarting Koin on Activity recreation.
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return

    startKoin {
        modules(
            appModule,
            module {
                single<SessionStore> {
                    sessionStore
                }
            }
        )
    }
}