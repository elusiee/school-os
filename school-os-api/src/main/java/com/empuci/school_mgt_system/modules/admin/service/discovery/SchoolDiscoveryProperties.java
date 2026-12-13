package com.empuci.school_mgt_system.modules.admin.service.discovery;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Configuration for the pre-authentication school discovery flow. */
@Component
@ConfigurationProperties(prefix = "app.school-discovery")
public class SchoolDiscoveryProperties {

    /** Identifier of the active HMAC key, stored alongside every keyed identifier. */
    private String hmacKeyId = "";
    private String hmacKey = "";
    /** Verify-only key retained while rows written with it are still live. */
    private String previousHmacKeyId = "";
    private String previousHmacKey = "";

    /** Dedicated signing secret; deliberately distinct from app.jwt.secret. */
    private String tokenSecret = "";

    private int codeTtlSeconds = 600;
    private int maxAttempts = 5;
    private int resendCooldownSeconds = 60;
    private int maxEmailsPerDay = 5;
    private int startLimitPerEmail = 5;
    private int startWindowSeconds = 900;
    private int startLimitPerIp = 20;
    private int selectionTtlSeconds = 300;
    private int cleanupRetentionHours = 24;

    public String getHmacKeyId() { return hmacKeyId; }
    public void setHmacKeyId(String hmacKeyId) { this.hmacKeyId = hmacKeyId; }
    public String getHmacKey() { return hmacKey; }
    public void setHmacKey(String hmacKey) { this.hmacKey = hmacKey; }
    public String getPreviousHmacKeyId() { return previousHmacKeyId; }
    public void setPreviousHmacKeyId(String previousHmacKeyId) { this.previousHmacKeyId = previousHmacKeyId; }
    public String getPreviousHmacKey() { return previousHmacKey; }
    public void setPreviousHmacKey(String previousHmacKey) { this.previousHmacKey = previousHmacKey; }
    public String getTokenSecret() { return tokenSecret; }
    public void setTokenSecret(String tokenSecret) { this.tokenSecret = tokenSecret; }
    public int getCodeTtlSeconds() { return codeTtlSeconds; }
    public void setCodeTtlSeconds(int codeTtlSeconds) { this.codeTtlSeconds = codeTtlSeconds; }
    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
    public int getResendCooldownSeconds() { return resendCooldownSeconds; }
    public void setResendCooldownSeconds(int resendCooldownSeconds) { this.resendCooldownSeconds = resendCooldownSeconds; }
    public int getMaxEmailsPerDay() { return maxEmailsPerDay; }
    public void setMaxEmailsPerDay(int maxEmailsPerDay) { this.maxEmailsPerDay = maxEmailsPerDay; }
    public int getStartLimitPerEmail() { return startLimitPerEmail; }
    public void setStartLimitPerEmail(int startLimitPerEmail) { this.startLimitPerEmail = startLimitPerEmail; }
    public int getStartWindowSeconds() { return startWindowSeconds; }
    public void setStartWindowSeconds(int startWindowSeconds) { this.startWindowSeconds = startWindowSeconds; }
    public int getStartLimitPerIp() { return startLimitPerIp; }
    public void setStartLimitPerIp(int startLimitPerIp) { this.startLimitPerIp = startLimitPerIp; }
    public int getSelectionTtlSeconds() { return selectionTtlSeconds; }
    public void setSelectionTtlSeconds(int selectionTtlSeconds) { this.selectionTtlSeconds = selectionTtlSeconds; }
    public int getCleanupRetentionHours() { return cleanupRetentionHours; }
    public void setCleanupRetentionHours(int cleanupRetentionHours) { this.cleanupRetentionHours = cleanupRetentionHours; }
}
