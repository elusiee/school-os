package com.empuci.schoolmgt.feature.auth.presentation

/** Only the public site key enters the isolated browser; never credentials or session tokens. */
data class CaptchaChallenge(val id: String, val siteKey: String, val action: String)

internal fun captchaHtml(challenge: CaptchaChallenge): String {
 require(Regex("[A-Za-z0-9_-]+").matches(challenge.siteKey)) { "Invalid reCAPTCHA site key" }
 require(Regex("[A-Za-z0-9_-]+").matches(challenge.id))
 require(challenge.action in listOf("login", "register", "forgot_password"))
 return """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
 <script>
 function reply(value) { window.location.href = 'schoolos-captcha://${challenge.id}/' + encodeURIComponent(value); }
 function ready() { grecaptcha.ready(function() { grecaptcha.execute('${challenge.siteKey}', {action:'${challenge.action}'}).then(reply).catch(function(){reply('ERROR');}); }); }
 </script><script async defer src="https://www.google.com/recaptcha/api.js?render=${challenge.siteKey}&onload=ready" onerror="reply('ERROR')"></script>
 </head><body></body></html>"""
}
internal fun captchaResult(url: String, challenge: CaptchaChallenge): Result<String>? {
 val prefix = "schoolos-captcha://${challenge.id}/"
 if (!url.startsWith(prefix)) return null
 val value = url.removePrefix(prefix)
 return if (value == "ERROR" || !Regex("[A-Za-z0-9_-]{1,16384}").matches(value)) Result.failure(IllegalStateException("Security verification failed. Please try again.")) else Result.success(value)
}
