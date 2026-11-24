package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.RecaptchaResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecaptchaService {

    // private static final String VERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";

    @Value("${google.recaptcha.verify.url}")
    private String VERIFY_URL;

    private final PlatformSettingManagerService settingManager;
    private final OrganizationRepository organizationRepository;
    private final RestTemplate restTemplate;   // must have timeouts — see §3

    /**
     * Convenience overload when the caller doesn't have the remote IP handy.
     * Pass remoteIp whenever possible — it improves v3 scoring accuracy.
     */
    public boolean verify(String token, String expectedAction) {
        return verify(token, expectedAction, null, null);
    }

    /**
     * @return true  → allowed through (either CAPTCHA disabled, or verification passed)
     *         false → CAPTCHA enabled and verification failed / misconfigured / Google unreachable
     */
    public boolean verify(String token, String expectedAction, String remoteIp) {
        return verify(token, expectedAction, remoteIp, null);
    }

    /**
     * School-aware verification. A blank schoolSlug is used by registration,
     * where the school does not exist yet and only the platform flag applies.
     */
    public boolean verify(String token, String expectedAction, String remoteIp, String schoolSlug) {
        var cfg = settingManager.loadRecaptchaConfig();
        boolean effectiveEnabled = cfg.enabled() && schoolAllows(schoolSlug);

        // Disabled → pass through (this is the ONLY case we skip)
        if (!effectiveEnabled) {
            return true;
        }

        // Enabled but misconfigured → fail CLOSED
        if (cfg.secretKey() == null || cfg.secretKey().isBlank()) {
            log.error("reCAPTCHA enabled but secret key is not configured — failing closed. "
                    + "Set it via PUT /admin/recaptcha");
            return false;
        }

        // Enabled, no client token → reject
        if (token == null || token.isBlank()) {
            log.warn("reCAPTCHA enabled but no token supplied by client");
            return false;
        }

        return callSiteVerify(cfg, token, expectedAction, remoteIp);
    }

    /** Effective enabled state for the public config endpoint. */
    public boolean isEnabledForSchool(String schoolSlug) {
        return settingManager.loadRecaptchaConfig().enabled() && schoolAllows(schoolSlug);
    }

    private boolean schoolAllows(String schoolSlug) {
        if (schoolSlug == null || schoolSlug.isBlank()) {
            return true;
        }
        return organizationRepository.findBySlug(schoolSlug.trim())
                .map(org -> Boolean.TRUE.equals(org.getRecaptchaEnabled()))
                .orElse(false);
    }

    private boolean callSiteVerify(PlatformSettingManagerService.RecaptchaConfig cfg,
                                   String token,
                                   String expectedAction,
                                   String remoteIp) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("secret",   cfg.secretKey());
            form.add("response", token);
            if (remoteIp != null && !remoteIp.isBlank()) {
                form.add("remoteip", remoteIp);
            }

            RecaptchaResponse resp =
                    restTemplate.postForObject(VERIFY_URL, form, RecaptchaResponse.class);

            if (resp == null) {
                log.warn("reCAPTCHA siteverify returned null body");
                return false;
            }
            if (!resp.success()) {
                log.info("reCAPTCHA verification failed: errorCodes={}", resp.errorCodes());
                return false;
            }
            if (expectedAction != null && !expectedAction.equals(resp.action())) {
                log.warn("reCAPTCHA action mismatch: expected='{}', got='{}'",
                        expectedAction, resp.action());
                return false;
            }
            if (resp.score() != null && resp.score() < cfg.minScore()) {
                log.info("reCAPTCHA score below threshold: score={}, threshold={}",
                        resp.score(), cfg.minScore());
                return false;
            }
            return true;

        } catch (Exception e) {
            // Google unreachable / 5xx / timeout → fail closed.
            // Do NOT fail open — that lets an attacker block Google's IPs
            // from your server and bypass CAPTCHA entirely.
            log.error("reCAPTCHA verification call failed — failing closed", e);
            return false;
        }
    }
}