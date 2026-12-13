-- LoanLedger Non-Destructive Schema Migration Script
-- Safe to run in MySQL Workbench; preserves all existing tables and data.

USE LoanLedger;

-- Ensure payments table exists with required foreign keys
CREATE TABLE IF NOT EXISTS payments (
    id INT PRIMARY KEY AUTO_INCREMENT,
    lender_id INT NOT NULL,
    loan_id INT NOT NULL,
    receipt_number VARCHAR(50) NOT NULL UNIQUE,
    payment_date DATE NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    reference_number VARCHAR(100) NULL,
    notes VARCHAR(500) NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payments_lender FOREIGN KEY (lender_id) REFERENCES lenders(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_payments_loan FOREIGN KEY (loan_id) REFERENCES loans(id) ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Ensure payment_allocations table exists with required foreign keys
CREATE TABLE IF NOT EXISTS payment_allocations (
    id INT PRIMARY KEY AUTO_INCREMENT,
    payment_id INT NOT NULL,
    instalment_id INT NOT NULL,
    amount_allocated DECIMAL(12, 2) NOT NULL,
    CONSTRAINT fk_alloc_payment FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_alloc_instalment FOREIGN KEY (instalment_id) REFERENCES instalments(id) ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Ensure expenses table exists
CREATE TABLE IF NOT EXISTS expenses (
    id INT PRIMARY KEY AUTO_INCREMENT,
    lender_id INT NOT NULL,
    category VARCHAR(50) NOT NULL,
    description VARCHAR(255) NOT NULL DEFAULT '',
    amount DECIMAL(12, 2) NOT NULL,
    expense_date DATE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_expenses_lender FOREIGN KEY (lender_id) REFERENCES lenders(id) ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Ensure audit_logs table exists
CREATE TABLE IF NOT EXISTS audit_logs (
    id INT PRIMARY KEY AUTO_INCREMENT,
    lender_id INT NOT NULL,
    action VARCHAR(50) NOT NULL,
    description VARCHAR(500) NOT NULL,
    action_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_lender FOREIGN KEY (lender_id) REFERENCES lenders(id) ON DELETE RESTRICT ON UPDATE CASCADE
);
