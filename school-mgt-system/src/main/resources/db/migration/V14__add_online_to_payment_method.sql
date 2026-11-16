-- flyway:clean-disabled=true
-- flyway:execute-in-transaction=false
ALTER TYPE payment_method_enum ADD VALUE 'ONLINE';
