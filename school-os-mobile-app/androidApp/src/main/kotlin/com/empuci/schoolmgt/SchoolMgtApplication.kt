package com.empuci.schoolmgt

import android.app.Application
import com.empuci.schoolmgt.BuildConfig
import io.sentry.android.core.SentryAndroid
import io.sentry.SentryOptions

class SchoolMgtApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.SENTRY_ENABLED && BuildConfig.SENTRY_DSN.isNotBlank()) {
            SentryAndroid.init(this) { options ->
                options.dsn = BuildConfig.SENTRY_DSN
                options.environment = BuildConfig.SENTRY_ENVIRONMENT
                options.release = BuildConfig.SENTRY_RELEASE
                options.isSendDefaultPii = false
                options.tracesSampleRate = 0.0
                options.isEnableAutoSessionTracking = false
                options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                    event.user = null
                    event.request?.let { req ->
                        req.cookies = null
                        req.headers?.let { headers -> SentrySanitizers.scrubHeaders(headers) }
                        req.queryString = null
                        req.data = null
                    }
                    event
                }
                options.beforeBreadcrumb = SentryOptions.BeforeBreadcrumbCallback { breadcrumb, _ ->
                    breadcrumb.message = SentrySanitizers.redactBearerMessage(breadcrumb.message)
                    breadcrumb
                }
            }
        }
    }
}
