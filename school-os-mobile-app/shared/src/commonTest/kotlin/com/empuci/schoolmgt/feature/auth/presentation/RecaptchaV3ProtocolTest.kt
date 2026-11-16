package com.empuci.schoolmgt.feature.auth.presentation

import com.empuci.schoolmgt.feature.auth.presentation.*
class RecaptchaV3ProtocolTest {
 @kotlin.test.Test fun validatesContract() {
 var n = 0
 fun verify(b: Boolean) { check(b); n++ }
 val challenge = CaptchaChallenge("abc123", "site_key", "login")
 verify(captchaHtml(challenge).contains("grecaptcha.execute('site_key', {action:'login'})"))
 verify(captchaHtml(challenge).contains("https://www.google.com/recaptcha/api.js"))
 verify(captchaResult("schoolos-captcha://abc123/token_value", challenge)?.getOrThrow() == "token_value")
 verify(captchaResult("schoolos-captcha://other/token_value", challenge) == null)
 verify(captchaResult("https://example.com/token", challenge) == null)
 verify(captchaResult("schoolos-captcha://abc123/ERROR", challenge)?.isFailure == true)
 verify(captchaResult("schoolos-captcha://abc123/", challenge)?.isFailure == true)
 verify(captchaResult("schoolos-captcha://abc123/<script>", challenge)?.isFailure == true)
 verify(captchaResult("schoolos-captcha://abc123/" + "x".repeat(16385), challenge)?.isFailure == true)
 verify(runCatching { captchaHtml(challenge.copy(siteKey = "'</script>")) }.isFailure)
 verify(runCatching { captchaHtml(challenge.copy(action = "random_action")) }.isFailure)
 verify(runCatching { captchaHtml(challenge.copy(id = "a/b")) }.isFailure)
 for(action in listOf("login", "register", "forgot_password")) verify(captchaHtml(challenge.copy(action = action)).contains("action:'$action'"))
 println("reCAPTCHA protocol tests passed: $n assertions")
}

}
