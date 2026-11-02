-- 1. Create the Student Bills Tracking Ledger Table
CREATE TABLE student_bills (
                               id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
                               fee_structure_id UUID NOT NULL REFERENCES fee_structures(id) ON DELETE RESTRICT,
                               total_amount DECIMAL(10,2) NOT NULL,
                               amount_paid DECIMAL(10,2) NOT NULL DEFAULT 0.00,
                               balance_due DECIMAL(10,2) NOT NULL,
                               status VARCHAR(30) NOT NULL DEFAULT 'PENDING', -- PENDING, PARTIALLY_PAID, PAID
                               created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               CONSTRAINT uq_student_bill_item UNIQUE (student_profile_id, fee_structure_id)
);

-- Optimize balance scans when generating a parent's dashboard billing invoice list
CREATE INDEX idx_student_bills_profile ON student_bills(student_profile_id);

-- 2. Adapt the transaction_items table to link back to the specific bill item being cleared
ALTER TABLE transaction_items ADD COLUMN student_bill_id UUID REFERENCES student_bills(id) ON DELETE RESTRICT;
