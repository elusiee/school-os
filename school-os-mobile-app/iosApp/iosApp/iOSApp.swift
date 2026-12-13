import SwiftUI
import Sentry

@main
struct iOSApp: App {
    init() {
        // Sentry init (errors/crashes only). Disabled unless explicitly enabled AND a DSN is set.
        // Set SENTRY_ENABLED=true (Bool or String) and SENTRY_DSN in Info.plist/build settings injection. Do NOT commit real DSNs.
        let enabledRaw = Bundle.main.object(forInfoDictionaryKey: "SENTRY_ENABLED")
        let enabled = (enabledRaw as? Bool == true) || ((enabledRaw as? String)?.lowercased() == "true")
        let dsn = Bundle.main.object(forInfoDictionaryKey: "SENTRY_DSN") as? String
        if enabled, let dsn, !dsn.isEmpty {
            SentrySDK.start { options in
                options.dsn = dsn
                options.environment = (Bundle.main.object(forInfoDictionaryKey: "SENTRY_ENVIRONMENT") as? String) ?? "development"
                if let release = Bundle.main.object(forInfoDictionaryKey: "SENTRY_RELEASE") as? String, !release.isEmpty {
                    options.releaseName = release
                } else {
                    let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0"
                    let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "0"
                    options.releaseName = "\(version) (\(build))"
                }
                options.sendDefaultPii = false
                options.enableAutoSessionTracking = false
                options.tracesSampleRate = 0
                options.beforeSend = { event in
                    event.user = nil
                    if let req = event.request {
                        req.cookies = nil
                        req.headers?.removeAll { key, _ in
                            SentrySanitizers.shouldRedactHeader(name: key)
                        }
                        req.queryString = nil
                        req.data = nil
                    }
                    return event
                }
                options.beforeBreadcrumb = { breadcrumb in
                    if let msg = breadcrumb.message {
                        breadcrumb.message = SentrySanitizers.redactBearer(in: msg)
                    }
                    return breadcrumb
                }
            }
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
