-- Create Accountant Manual Payments Audit Ledger
CREATE TABLE IF NOT EXISTS manual_payment_audits (
                                                     id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                                     transaction_id UUID NOT NULL REFERENCES transactions(id) ON DELETE RESTRICT,
                                                     accountant_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
                                                     note TEXT NOT NULL,
                                                     logged_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Optimize historical lookup audits inside the accountant's panel dashboard
CREATE INDEX IF NOT EXISTS idx_mpa_transaction ON manual_payment_audits(transaction_id);
