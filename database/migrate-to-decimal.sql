-- =======================================================
-- Migration: Change monetary columns to DECIMAL(12,2)
-- Safe to run on existing MySQL 8.0 databases.
-- Preserves existing nullability and default values.
-- =======================================================

USE myfinancedb;

-- 1. Users table
ALTER TABLE users 
    MODIFY COLUMN monthly_income DECIMAL(12,2) DEFAULT 0.00,
    MODIFY COLUMN cash_in_hand   DECIMAL(12,2) DEFAULT 0.00;

-- 2. Expenses table
ALTER TABLE expenses 
    MODIFY COLUMN amount DECIMAL(12,2) NOT NULL;

-- 3. Cash Entries table
ALTER TABLE cash_entries 
    MODIFY COLUMN amount DECIMAL(12,2) NOT NULL;

-- 4. Budgets table
ALTER TABLE budgets 
    MODIFY COLUMN limit_amount DECIMAL(12,2) NOT NULL,
    MODIFY COLUMN spent_amount DECIMAL(12,2) DEFAULT 0.00;

-- 5. Goals table
ALTER TABLE goals 
    MODIFY COLUMN target_amount DECIMAL(12,2) NOT NULL,
    MODIFY COLUMN saved_amount  DECIMAL(12,2) DEFAULT 0.00;

-- 6. SMS Queue table
ALTER TABLE sms_queue 
    MODIFY COLUMN parsed_amount DECIMAL(12,2);
