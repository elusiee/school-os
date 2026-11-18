package com.empuci.school_mgt_system.common.twofactor;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for TOTP two-factor authentication.
 *
 * <p>The encryption key is deliberately not defaulted in the production
 * properties. {@link TwoFactorSecretCipher} refuses to start when 2FA is
 * enabled and the key is missing or malformed.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.security.2fa")
public class TwoFactorProperties {

    /** Master switch for the whole feature. */
    private boolean enabled = true;

    /** Name shown inside Google Authenticator. */
    private String issuer = "School OS";

    /** TOTP time step, in seconds (RFC 6238 default is 30). */
    private int periodSeconds = 30;

    /** Number of digits in a generated code (RFC 6238 default is 6). */
    private int digits = 6;

    /** Accepted clock drift, in time steps, in either direction. */
    private int window = 1;

    /** Lifetime of a password-login challenge, in seconds. */
    private int challengeTtlSeconds = 300;

    /** Lifetime of a pending enrollment secret, in seconds. */
    private int enrollmentTtlSeconds = 600;

    /** Number of recovery codes issued per account. */
    private int recoveryCodeCount = 10;

    /** Failed attempts allowed per account/IP inside one window. */
    private int maxAttempts = 5;

    /** Length of the failed-attempt window, in seconds. */
    private int attemptWindowSeconds = 900;

    /** When true, platform administrators are prompted to enroll after login. */
    private boolean adminRequired = false;

    /** Base64-encoded 32-byte AES-256 key. Never commit a real value. */
    private String encryptionKey;
}
