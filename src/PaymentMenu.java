import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class PaymentMenu {

    private final PaymentService paymentService;
    private final LoanService loanService;
    private final InstalmentService instalmentService;
    private final Scanner scanner;

    public PaymentMenu(PaymentService paymentService, LoanService loanService,
                       InstalmentService instalmentService, Scanner scanner) {
        this.paymentService = paymentService;
        this.loanService = loanService;
        this.instalmentService = instalmentService;
        this.scanner = scanner;
    }

    public void display() {
        boolean back = false;

        while (!back) {
            printMenu();
            System.out.print("Enter your choice: ");
            String input = scanner.nextLine().trim();
            System.out.println();

            int choice = toInt(input);

            switch (choice) {
                case 1:
                    handleRecordPayment();
                    break;
                case 2:
                    handleViewAllPayments();
                    break;
                case 3:
                    handleViewPaymentHistoryByLoan();
                    break;
                case 4:
                    handleViewPaymentDetails();
                    break;
                case 5:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid choice. Enter a number between 1 and 5.");
                    System.out.println();
                    break;
            }
        }
    }

    private void printMenu() {
        System.out.println("============================================");
        System.out.println("          PAYMENT MANAGEMENT");
        System.out.println("============================================");
        System.out.println("1. Record Payment");
        System.out.println("2. View All Payments");
        System.out.println("3. View Payment History by Loan");
        System.out.println("4. View Payment Details");
        System.out.println("5. Return to Main Menu");
        System.out.println("============================================");
    }

    private void handleRecordPayment() {
        System.out.println("--- Record Payment ---");

        try {
            List<Loan> activeLoans = loanService.getActiveLoans();
            if (activeLoans.isEmpty()) {
                System.out.println("No active loans found.");
                System.out.println();
                return;
            }
            printActiveLoans(activeLoans);
        } catch (SQLException e) {
            System.out.println("[Database Error] Could not load active loans: " + e.getMessage());
            System.out.println();
            return;
        }

        System.out.print("Enter Loan ID: ");
        int loanId = toInt(scanner.nextLine().trim());
        if (loanId <= 0) {
            System.out.println("Invalid Loan ID.");
            System.out.println();
            return;
        }

        Loan selectedLoan;
        List<Instalment> instalments;
        try {
            selectedLoan = loanService.getLoanById(loanId);
            if (!selectedLoan.isActive()) {
                System.out.println("[Error] Payments can only be recorded for active loans. Status: "
                        + selectedLoan.getStatus());
                System.out.println();
                return;
            }
            instalments = instalmentService.getInstalmentsByLoanId(loanId);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
            return;
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
            return;
        }

        System.out.println("Loan Outstanding Balance: " + money(selectedLoan.getOutstandingBalance()));

        List<Instalment> unpaidInstalments = new ArrayList<>();
        for (Instalment inst : instalments) {
            if (!"PAID".equalsIgnoreCase(inst.getStatus())
                    && inst.getOutstandingAmount() != null
                    && inst.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0) {
                unpaidInstalments.add(inst);
            }
        }

        if (!unpaidInstalments.isEmpty()) {
            printInstalments(unpaidInstalments);
        } else {
            System.out.println("No unpaid instalments found; payment will reduce loan balance directly.");
        }

        BigDecimal amount = readBigDecimal("Enter Payment Amount: ");
        LocalDate paymentDate = readDate("Enter Payment Date [YYYY-MM-DD] (press Enter for today): ", LocalDate.now());
        String paymentMethod = readPaymentMethod();

        System.out.print("Enter Transaction Reference (optional, press Enter to skip): ");
        String referenceNumber = scanner.nextLine().trim();
        if (referenceNumber.isEmpty()) {
            referenceNumber = null;
        }

        System.out.print("Enter Notes (optional, press Enter to skip): ");
        String notes = scanner.nextLine().trim();
        if (notes.isEmpty()) {
            notes = null;
        }

        List<PaymentAllocation> manualAllocations = null;
        if (!unpaidInstalments.isEmpty()) {
            System.out.println("Allocation Mode:  1. Auto-Allocate (Oldest Instalment First)  2. Manual Allocation");
            System.out.print("Select (1-2): ");
            int allocMode = toInt(scanner.nextLine().trim());
            if (allocMode == 2) {
                manualAllocations = readManualAllocations(amount);
            }
        }

        try {
            Payment saved = paymentService.recordPayment(
                    loanId, amount, paymentDate, paymentMethod, referenceNumber, notes, manualAllocations);

            System.out.println();
            System.out.println("Payment recorded successfully!");
            List<PaymentAllocation> savedAllocs = paymentService.getAllocationsByPaymentId(saved.getId());
            printPaymentDetails(saved, savedAllocs);

            Loan updatedLoan = loanService.getLoanById(loanId);
            System.out.println("Updated Loan Status: " + updatedLoan.getStatus()
                    + " | Loan Outstanding Balance: " + money(updatedLoan.getOutstandingBalance()));
            System.out.println();

        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private List<PaymentAllocation> readManualAllocations(BigDecimal paymentAmount) {
        List<PaymentAllocation> list = new ArrayList<>();
        BigDecimal remaining = paymentAmount;

        while (remaining.compareTo(BigDecimal.ZERO) > 0) {
            System.out.println("Remaining amount to allocate: " + money(remaining));
            System.out.print("Enter Instalment ID (or 0 to finish): ");
            int instId = toInt(scanner.nextLine().trim());
            if (instId <= 0) {
                break;
            }
            BigDecimal allocAmt = readBigDecimal("Enter amount for Instalment ID " + instId + ": ");
            list.add(new PaymentAllocation(0, instId, allocAmt));
            remaining = remaining.subtract(allocAmt);
        }
        return list;
    }

    private void handleViewAllPayments() {
        System.out.println("--- All Payments ---");
        try {
            List<Payment> payments = paymentService.getAllPayments();
            printPaymentTable(payments);
        } catch (SQLException e) {
            System.out.println("[Database Error] Could not retrieve payments: " + e.getMessage());
            System.out.println();
        }
    }

    private void handleViewPaymentHistoryByLoan() {
        System.out.println("--- Payment History by Loan ---");
        System.out.print("Enter Loan ID: ");
        int loanId = toInt(scanner.nextLine().trim());

        if (loanId <= 0) {
            System.out.println("Invalid Loan ID.");
            System.out.println();
            return;
        }

        try {
            List<Payment> payments = paymentService.getPaymentsByLoanId(loanId);
            if (payments.isEmpty()) {
                System.out.println("No payments found for Loan ID " + loanId + ".");
                System.out.println();
            } else {
                printPaymentTable(payments);
            }
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleViewPaymentDetails() {
        System.out.println("--- Payment Details ---");
        System.out.print("Enter Payment ID: ");
        int paymentId = toInt(scanner.nextLine().trim());

        if (paymentId <= 0) {
            System.out.println("Invalid Payment ID.");
            System.out.println();
            return;
        }

        try {
            Payment payment = paymentService.getPaymentById(paymentId);
            List<PaymentAllocation> allocations = paymentService.getAllocationsByPaymentId(paymentId);
            printPaymentDetails(payment, allocations);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void printActiveLoans(List<Loan> loans) {
        System.out.println("Active Loans:");
        System.out.println("+-----+----------------------+--------------+--------------+--------------+");
        System.out.printf("| %-3s | %-20s | %-12s | %-12s | %-12s |%n",
                "ID", "Borrower", "Principal", "Total Pay", "Outstanding");
        System.out.println("+-----+----------------------+--------------+--------------+--------------+");
        for (Loan l : loans) {
            String name = l.getBorrowerName() != null ? l.getBorrowerName() : "ID:" + l.getBorrowerId();
            System.out.printf("| %-3d | %-20s | %-12s | %-12s | %-12s |%n",
                    l.getId(),
                    shorten(name, 20),
                    money(l.getPrincipal()),
                    money(l.getTotalPayable()),
                    money(l.getOutstandingBalance()));
        }
        System.out.println("+-----+----------------------+--------------+--------------+--------------+");
        System.out.println();
    }

    private void printInstalments(List<Instalment> instalments) {
        System.out.println("Loan Instalments:");
        System.out.println("+-----+--------+------------+--------------+--------------+--------------+----------+");
        System.out.printf("| %-3s | %-6s | %-10s | %-12s | %-12s | %-12s | %-8s |%n",
                "ID", "Inst #", "Due Date", "Amount Due", "Paid Amount", "Outstanding", "Status");
        System.out.println("+-----+--------+------------+--------------+--------------+--------------+----------+");
        for (Instalment inst : instalments) {
            System.out.printf("| %-3d | %-6d | %-10s | %-12s | %-12s | %-12s | %-8s |%n",
                    inst.getId(),
                    inst.getInstallmentNumber(),
                    inst.getDueDate() != null ? inst.getDueDate().toString() : "-",
                    money(inst.getAmountDue()),
                    money(inst.getAmountPaid()),
                    money(inst.getOutstandingAmount()),
                    inst.getStatus());
        }
        System.out.println("+-----+--------+------------+--------------+--------------+--------------+----------+");
        System.out.println();
    }

    private void printPaymentTable(List<Payment> payments) {
        if (payments == null || payments.isEmpty()) {
            System.out.println("No payments found.");
            System.out.println();
            return;
        }

        System.out.println("+-----+--------------------------+---------+--------------+--------------+-----------------+");
        System.out.printf("| %-3s | %-24s | %-7s | %-12s | %-12s | %-15s |%n",
                "ID", "Receipt Number", "Loan ID", "Payment Date", "Amount", "Method");
        System.out.println("+-----+--------------------------+---------+--------------+--------------+-----------------+");

        for (Payment p : payments) {
            System.out.printf("| %-3d | %-24s | %-7d | %-12s | %-12s | %-15s |%n",
                    p.getId(),
                    shorten(p.getReceiptNumber(), 24),
                    p.getLoanId(),
                    p.getPaymentDate() != null ? p.getPaymentDate().toString() : "-",
                    money(p.getAmount()),
                    shorten(p.getPaymentMethod(), 15));
        }

        System.out.println("+-----+--------------------------+---------+--------------+--------------+-----------------+");
        System.out.println("Total: " + payments.size() + " payment(s)");
        System.out.println();
    }

    private void printPaymentDetails(Payment p, List<PaymentAllocation> allocations) {
        System.out.println("============================================");
        System.out.println("              PAYMENT DETAILS               ");
        System.out.println("============================================");
        System.out.println("Payment ID        : " + p.getId());
        System.out.println("Receipt Number    : " + p.getReceiptNumber());
        System.out.println("Loan ID           : " + p.getLoanId());
        System.out.println("Payment Date      : " + (p.getPaymentDate() != null ? p.getPaymentDate() : "-"));
        System.out.println("Amount            : " + money(p.getAmount()));
        System.out.println("Payment Method    : " + p.getPaymentMethod());
        System.out.println("Reference Number  : " + (p.getReferenceNumber() != null ? p.getReferenceNumber() : "-"));
        System.out.println("Notes             : " + (p.getNotes() != null ? p.getNotes() : "-"));
        System.out.println("Created At        : " + (p.getCreatedAt() != null ? p.getCreatedAt() : "-"));
        if (allocations != null && !allocations.isEmpty()) {
            System.out.println("--- Allocations ---");
            for (PaymentAllocation alloc : allocations) {
                System.out.println("  Instalment ID " + alloc.getInstalmentId()
                        + " -> Allocated: " + money(alloc.getAmountAllocated()));
            }
        }
        System.out.println("============================================");
        System.out.println();
    }

    private Instalment findInstalmentById(List<Instalment> instalments, int instalmentId) {
        for (Instalment inst : instalments) {
            if (inst.getId() == instalmentId) {
                return inst;
            }
        }
        return null;
    }

    private BigDecimal readBigDecimal(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            try {
                return new BigDecimal(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount. Please enter a numeric value (e.g. 2000.00).");
            }
        }
    }

    private LocalDate readDate(String prompt, LocalDate defaultValue) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                return defaultValue;
            }
            try {
                return LocalDate.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date format. Please use YYYY-MM-DD (or press Enter for today).");
            }
        }
    }

    private String readPaymentMethod() {
        while (true) {
            System.out.println("Payment Method:  1. Cash  2. Bank Transfer  3. UPI  4. Cheque  5. Other");
            System.out.print("Select (1-5): ");
            String input = scanner.nextLine().trim();
            switch (input) {
                case "1":
                    return "CASH";
                case "2":
                    return "BANK_TRANSFER";
                case "3":
                    return "UPI";
                case "4":
                    return "CHEQUE";
                case "5":
                    return "OTHER";
                default:
                    if ("CASH".equalsIgnoreCase(input)
                            || "BANK_TRANSFER".equalsIgnoreCase(input)
                            || "UPI".equalsIgnoreCase(input)
                            || "CHEQUE".equalsIgnoreCase(input)
                            || "OTHER".equalsIgnoreCase(input)) {
                        return input.toUpperCase();
                    }
                    System.out.println("Invalid selection. Please choose 1 to 5.");
            }
        }
    }

    private String money(BigDecimal amount) {
        if (amount == null) {
            return "0.00";
        }
        return String.format("%,.2f", amount);
    }

    private String shorten(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() > max ? text.substring(0, max - 3) + "..." : text;
    }

    private int toInt(String input) {
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
