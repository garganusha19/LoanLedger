import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

public class ReportMenu {

    private final ReportService reportService;
    private final Scanner scanner;

    public ReportMenu(ReportService reportService, Scanner scanner) {
        this.reportService = reportService;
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
                    handleFinancialSummary();
                    break;
                case 2:
                    handleLoanAndInstalmentReport();
                    break;
                case 3:
                    handlePaymentMethodReport();
                    break;
                case 4:
                    handleExpenseCategoryReport();
                    break;
                case 5:
                    handleOverdueDetailReport();
                    break;
                case 6:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid choice. Enter a number between 1 and 6.");
                    System.out.println();
                    break;
            }
        }
    }

    private void printMenu() {
        System.out.println("============================================");
        System.out.println("                  REPORTS                   ");
        System.out.println("============================================");
        System.out.println("  1. Overall Financial Summary");
        System.out.println("  2. Loan & Instalment Status Report");
        System.out.println("  3. Payment-Method-Wise Collections");
        System.out.println("  4. Category-Wise Expense Report");
        System.out.println("  5. Overdue Instalments Detail Report");
        System.out.println("  6. Return to Main Menu");
        System.out.println("============================================");
    }

    private void handleFinancialSummary() {
        System.out.println("--- Overall Financial Summary ---");
        try {
            int totalBorrowers = reportService.getTotalBorrowers();
            BigDecimal[] loanSummary = reportService.getLoanSummary();
            BigDecimal totalCollected = reportService.getTotalPaymentsCollected();
            BigDecimal totalExpenses = reportService.getTotalExpenses();
            BigDecimal netCollection = totalCollected.subtract(totalExpenses);

            System.out.println("Total Borrowers            : " + totalBorrowers);
            System.out.println("Total Loans                : " + loanSummary[0].intValue());
            System.out.println("Total Amount Disbursed     : " + money(loanSummary[3]));
            System.out.println("Total Expected Interest    : " + money(loanSummary[5]));
            System.out.println("Total Payments Collected   : " + money(totalCollected));
            System.out.println("Outstanding Loan Balance   : " + money(loanSummary[4]));
            System.out.println("Total Expenses             : " + money(totalExpenses));
            System.out.println("--------------------------------------------");
            System.out.println("Net Collection (Col - Exp) : " + money(netCollection));
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleLoanAndInstalmentReport() {
        System.out.println("--- Loan & Instalment Status Report ---");
        try {
            BigDecimal[] loanSummary = reportService.getLoanSummary();
            int overdueLoans = reportService.getOverdueLoansCount();
            BigDecimal[] instSummary = reportService.getInstalmentSummary();

            System.out.println("Loans:");
            System.out.println("  Active Loans       : " + loanSummary[1].intValue());
            System.out.println("  Completed Loans    : " + loanSummary[2].intValue());
            System.out.println("  Overdue Loans      : " + overdueLoans);
            System.out.println();
            System.out.println("Instalments:");
            System.out.println("  Pending            : " + instSummary[0].intValue());
            System.out.println("  Partial            : " + instSummary[1].intValue());
            System.out.println("  Overdue            : " + instSummary[2].intValue());
            System.out.println("  Overdue Amount     : " + money(instSummary[3]));
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handlePaymentMethodReport() {
        System.out.println("--- Payment-Method-Wise Collections ---");
        try {
            List<String[]> summary = reportService.getPaymentMethodSummary();
            if (summary.isEmpty()) {
                System.out.println("No payments found.");
                System.out.println();
                return;
            }
            System.out.println("+--------------------+----------+----------------+");
            System.out.printf("| %-18s | %-8s | %-14s |%n", "Payment Method", "Count", "Total Amount");
            System.out.println("+--------------------+----------+----------------+");
            for (String[] row : summary) {
                System.out.printf("| %-18s | %-8s | %-14s |%n",
                        shorten(row[0], 18), row[1], money(new BigDecimal(row[2])));
            }
            System.out.println("+--------------------+----------+----------------+");
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleExpenseCategoryReport() {
        System.out.println("--- Category-Wise Expense Report ---");
        try {
            List<String[]> summary = reportService.getExpenseCategorySummary();
            if (summary.isEmpty()) {
                System.out.println("No expenses found.");
                System.out.println();
                return;
            }
            System.out.println("+--------------------+----------+----------------+");
            System.out.printf("| %-18s | %-8s | %-14s |%n", "Category", "Count", "Total Amount");
            System.out.println("+--------------------+----------+----------------+");
            for (String[] row : summary) {
                System.out.printf("| %-18s | %-8s | %-14s |%n",
                        shorten(row[0], 18), row[1], money(new BigDecimal(row[2])));
            }
            System.out.println("+--------------------+----------+----------------+");
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleOverdueDetailReport() {
        System.out.println("--- Overdue Instalments Detail Report ---");
        try {
            List<String[]> overdue = reportService.getOverdueInstalmentsDetail();
            if (overdue.isEmpty()) {
                System.out.println("No overdue instalments found.");
                System.out.println();
                return;
            }
            System.out.println("+---------+----------------------+-----------------+--------+------------+--------------+----------+");
            System.out.printf("| %-7s | %-20s | %-15s | %-6s | %-10s | %-12s | %-8s |%n",
                    "Loan ID", "Borrower", "Phone", "Inst #", "Due Date", "Overdue Amt", "Status");
            System.out.println("+---------+----------------------+-----------------+--------+------------+--------------+----------+");
            for (String[] row : overdue) {
                System.out.printf("| %-7s | %-20s | %-15s | %-6s | %-10s | %-12s | %-8s |%n",
                        row[0], shorten(row[1], 20), row[2], row[3], row[4], money(new BigDecimal(row[5])), row[6]);
            }
            System.out.println("+---------+----------------------+-----------------+--------+------------+--------------+----------+");
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private String money(BigDecimal amount) {
        if (amount == null) return "0.00";
        return String.format("%,.2f", amount.doubleValue());
    }

    private String shorten(String text, int max) {
        if (text == null) return "";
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
