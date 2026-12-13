import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

public class DashboardMenu {

    private final DashboardService dashboardService;
    private final Scanner scanner;

    public DashboardMenu(DashboardService dashboardService, Scanner scanner) {
        this.dashboardService = dashboardService;
        this.scanner = scanner;
    }

    public void display() {
        boolean back = false;

        while (!back) {
            renderDashboard();
            System.out.println("  1. Refresh Dashboard");
            System.out.println("  2. Return to Main Menu");
            System.out.print("Enter your choice: ");
            String input = scanner.nextLine().trim();
            System.out.println();

            int choice = toInt(input);
            if (choice == 2) {
                back = true;
            } else if (choice != 1) {
                System.out.println("Invalid choice. Enter 1 or 2.");
                System.out.println();
            }
        }
    }

    private void renderDashboard() {
        try {
            int borrowerCount = dashboardService.getBorrowerCount();
            BigDecimal[] loanOverview = dashboardService.getLoanOverview();
            BigDecimal totalCollected = dashboardService.getTotalCollected();
            BigDecimal totalExpenses = dashboardService.getTotalExpenses();
            int[] instOverview = dashboardService.getInstalmentOverview();
            List<String[]> recentPayments = dashboardService.getRecentPayments(5);

            System.out.println("==================================================");
            System.out.println("                 LENDER DASHBOARD                 ");
            System.out.println("==================================================");
            System.out.println("  Total Borrowers         : " + borrowerCount);
            System.out.println("  Active Loans            : " + loanOverview[0].intValue());
            System.out.println("  Completed Loans         : " + loanOverview[1].intValue());
            System.out.println("  Total Disbursed         : " + money(loanOverview[2]));
            System.out.println("  Total Collected         : " + money(totalCollected));
            System.out.println("  Outstanding Balance     : " + money(loanOverview[3]));
            System.out.println("  Total Expenses          : " + money(totalExpenses));
            System.out.println("--------------------------------------------------");
            System.out.println("  Pending Instalments     : " + instOverview[0]);
            System.out.println("  Partial Instalments     : " + instOverview[1]);
            System.out.println("  Overdue Instalments     : " + instOverview[2]);
            System.out.println("  Upcoming Instalments    : " + instOverview[3]);
            System.out.println("--------------------------------------------------");
            System.out.println("  Recent Payments (Latest 5):");
            if (recentPayments.isEmpty()) {
                System.out.println("    No payments recorded yet.");
            } else {
                for (String[] p : recentPayments) {
                    System.out.printf("    [%s] %s | %s | %s (%s)%n",
                            p[1], p[0], money(new BigDecimal(p[2])), p[4], p[3]);
                }
            }
            System.out.println("==================================================");
            System.out.println();

        } catch (SQLException e) {
            System.out.println("[Database Error] Could not load dashboard: " + e.getMessage());
            System.out.println();
        }
    }

    private String money(BigDecimal amount) {
        if (amount == null) return "0.00";
        return String.format("%,.2f", amount.doubleValue());
    }

    private int toInt(String input) {
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
