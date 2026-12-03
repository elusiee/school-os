package com.empuci.school_mgt_system.modules.finance.model;

import com.empuci.school_mgt_system.modules.finance.dto.response.TransactionInitResponse;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import java.util.Map;

/**
 * Common abstraction contract for handling downstream payment gateways platform-wide.
 */
public interface PaymentGatewayStrategy {

    /**
     * Checks if this strategy implementation supports the targeted payment vendor string.
     */
    boolean supports(String gatewayName);

    /**
     * Executes the runtime initialization handshake request with the target provider API.
     */
    TransactionInitResponse initializeCheckout(Transaction transaction, User payer, long amountInKobo);

    /**
     * Executes checkout initialization with an explicit return callback URL for post-payment redirect.
     */
    default TransactionInitResponse initializeCheckout(
            Transaction transaction, User payer, long amountInKobo, String callbackUrl) {
        return initializeCheckout(transaction, payer, amountInKobo);
    }

    /**
     * Verifies whether an inbound payload signature checksum string matches the gateway's secret.
     */
    boolean isValidSignature(byte[] rawBody, String signature);

    /**
     * Confirms the payment settlement parameters directly via a synchronous API call to the gateway provider.
     */
    boolean verifyTransactionSettlement(String paymentReference, Transaction pendingTx);
}
