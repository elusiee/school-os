package com.empuci.school_mgt_system.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Getter
@Configuration
public class PaystackConfig {

    private final String secretKey;
    private final String publicKey;

    public PaystackConfig(
            @Value("${PAYSTACK_SECRET_KEY:}") String secretKey,
            @Value("${PAYSTACK_PUBLIC_KEY:}") String publicKey) {
        this.secretKey = secretKey;
        this.publicKey = publicKey;
    }

}
