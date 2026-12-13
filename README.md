# LoanLedger

A console-based Loan Management System built with Java and MySQL (JDBC) for small lending businesses and independent lenders. Each lender has an isolated workspace for managing borrowers, loans, instalments, payments, expenses, reports, dashboard metrics, and audit logs.

---

## Technology Stack

| Technology | Detail | Purpose |
|---|---|---|
| **Java** | JDK 22 (non-Maven `src/`, `lib/`, `bin/`) | Core console application |
| **MySQL** | MySQL 8.x | Relational database server |
| **MySQL Connector/J** | `lib/mysql-connector-j.jar` | JDBC driver for MySQL |
| **MySQL Workbench** | GUI Tool | Manual database & schema management |

## Project Structure

```text
LoanLedger/
├── .vscode/
│   └── settings.json            # VS Code Java sourcePaths & referencedLibraries
├── bin/                         # Compiled .class files
├── lib/
│   └── mysql-connector-j.jar    # MySQL JDBC Driver
├── src/                         # All Java source files (default package)
│   ├── Main.java
│   ├── DBConnection.java
│   ├── InputValidator.java
│   ├── Lender.java / AuthService.java / LoginMenu.java
│   ├── Borrower.java / BorrowerService.java / BorrowerMenu.java
│   ├── Loan.java / LoanService.java / LoanMenu.java
│   ├── Instalment.java / InstalmentService.java / InstalmentMenu.java
│   ├── Payment.java / PaymentAllocation.java / PaymentService.java / PaymentMenu.java
│   ├── Expense.java / ExpenseService.java / ExpenseMenu.java
│   ├── ReportService.java / ReportMenu.java
│   ├── DashboardService.java / DashboardMenu.java
│   └── AuditLog.java / AuditLogService.java / AuditLogMenu.java
├── schema_migration.sql         # Non-destructive SQL schema migration script
└── README.md
```

## Database Setup & JDBC Configuration

1. Open **MySQL Workbench** and ensure the `LoanLedger` database exists.
2. Run [`schema_migration.sql`](schema_migration.sql) if setting up `payments`, `payment_allocations`, `expenses`, or `audit_logs`. Existing tables (`lenders`, `borrowers`, `loans`, `instalments`) and `DECIMAL(8,4)` interest-rate precision are preserved.
3. Verify your MySQL URL, username, and password in `src/DBConnection.java`:
   ```java
   private static final String URL = "jdbc:mysql://localhost:3306/LoanLedger?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
   ```

## How to Compile and Run

Open a terminal in `E:\LoanLedger`:

### Compile:
```cmd
javac -cp "lib\mysql-connector-j.jar" -d bin src\*.java
```

### Run:
```cmd
java -cp "bin;lib\mysql-connector-j.jar" Main
```
*(In PowerShell, use `java -cp "bin;lib/mysql-connector-j.jar" Main`.)*

## Application Menu Overview

- **Authentication:** `1. Login`, `2. Sign Up`, `3. Exit`
- **Main Menu:**
  1. Borrowers
  2. Loans
  3. Instalments
  4. Payments
  5. Reports
  6. Expenses
  7. Dashboard
  8. Audit Logs
  9. Logout
  10. Exit
