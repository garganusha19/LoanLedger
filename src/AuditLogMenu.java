import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

public class AuditLogMenu {

    private final AuditLogService auditLogService;
    private final Scanner scanner;

    public AuditLogMenu(AuditLogService auditLogService, Scanner scanner) {
        this.auditLogService = auditLogService;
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
                    handleViewRecentLogs();
                    break;
                case 2:
                    handleViewAllLogs();
                    break;
                case 3:
                    handleFilterByAction();
                    break;
                case 4:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid choice. Enter a number between 1 and 4.");
                    System.out.println();
                    break;
            }
        }
    }

    private void printMenu() {
        System.out.println("============================================");
        System.out.println("                 AUDIT LOGS                 ");
        System.out.println("============================================");
        System.out.println("  1. View Recent Activities (Latest 20)");
        System.out.println("  2. View All Audit Logs");
        System.out.println("  3. Filter Logs by Action");
        System.out.println("  4. Return to Main Menu");
        System.out.println("============================================");
    }

    private void handleViewRecentLogs() {
        System.out.println("--- Recent Audit Activities ---");
        try {
            List<AuditLog> logs = auditLogService.getRecentLogs(20);
            printAuditTable(logs);
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleViewAllLogs() {
        System.out.println("--- All Audit Logs ---");
        try {
            List<AuditLog> logs = auditLogService.getAllLogs();
            printAuditTable(logs);
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleFilterByAction() {
        System.out.println("--- Filter Audit Logs by Action ---");
        System.out.println("Actions: BORROWER_ADD, BORROWER_UPDATE, BORROWER_DEACTIVATE,");
        System.out.println("         LOAN_CREATE, LOAN_STATUS_UPDATE, LOAN_CLOSE, PAYMENT_RECORD,");
        System.out.println("         EXPENSE_ADD, EXPENSE_UPDATE, EXPENSE_DELETE");
        System.out.print("Enter Action Name: ");
        String action = scanner.nextLine().trim();
        System.out.println();

        try {
            List<AuditLog> logs = auditLogService.getLogsByAction(action);
            printAuditTable(logs);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void printAuditTable(List<AuditLog> logs) {
        if (logs == null || logs.isEmpty()) {
            System.out.println("No audit logs found.");
            System.out.println();
            return;
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

        System.out.println("+-----+----------------------+----------------------------------------------------+------------------+");
        System.out.printf("| %-3s | %-20s | %-50s | %-16s |%n",
                "ID", "Action", "Description", "Date/Time");
        System.out.println("+-----+----------------------+----------------------------------------------------+------------------+");

        for (AuditLog log : logs) {
            String dateStr = log.getActionDate() != null ? log.getActionDate().format(fmt) : "-";
            System.out.printf("| %-3d | %-20s | %-50s | %-16s |%n",
                    log.getId(),
                    shorten(log.getAction(), 20),
                    shorten(log.getDescription(), 50),
                    dateStr);
        }

        System.out.println("+-----+----------------------+----------------------------------------------------+------------------+");
        System.out.println("Total: " + logs.size() + " log(s)");
        System.out.println();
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
