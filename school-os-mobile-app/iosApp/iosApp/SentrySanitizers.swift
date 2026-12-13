import Foundation

enum SentrySanitizers {
    static func redactBearer(in message: String) -> String {
        guard let regex = try? NSRegularExpression(pattern: "(?i)bearer\\s+[A-Za-z0-9._\\-]+", options: []) else {
            return message
        }
        let range = NSRange(message.startIndex..., in: message)
        return regex.stringByReplacingMatches(in: message, options: [], range: range, withTemplate: "Bearer [REDACTED]")
    }

    static func shouldRedactHeader(name: String) -> Bool {
        let lower = name.lowercased()
        return lower == "authorization" || lower == "cookie" || lower == "set-cookie"
    }
}
