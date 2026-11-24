package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.modules.finance.model.PaymentGatewayStrategy;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class PaymentGatewayResolver {

    private final List<PaymentGatewayStrategy> strategies;

    public PaymentGatewayResolver(List<PaymentGatewayStrategy> strategies) {
        this.strategies = strategies;
    }

    public PaymentGatewayStrategy resolve(String gatewayName) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(gatewayName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No registered strategy found for payment provider: " + gatewayName));
    }
}
