import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Scanner;

public class ExpenseMenu {

    private final ExpenseService expenseService;
    private final Scanner scanner;

    public ExpenseMenu(ExpenseService expenseService, Scanner scanner) {
        this.expenseService = expenseService;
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
                    handleAddExpense();
                    break;
                case 2:
                    handleViewAllExpenses();
                    break;
                case 3:
                    handleSearchExpense();
                    break;
                case 4:
                    handleUpdateExpense();
                    break;
                case 5:
                    handleDeleteExpense();
                    break;
                case 6:
                    handleViewTotalExpenses();
                    break;
                case 7:
                    handleFilterByCategory();
                    break;
                case 8:
                    handleFilterByDateRange();
                    break;
                case 9:
                    handleCategorySummary();
                    break;
                case 10:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid choice. Enter a number between 1 and 10.");
                    System.out.println();
                    break;
            }
        }
    }

    private void printMenu() {
        System.out.println("============================================");
        System.out.println("             EXPENSE MANAGEMENT             ");
        System.out.println("============================================");
        System.out.println("  1. Add Expense");
        System.out.println("  2. View All Expenses");
        System.out.println("  3. Search Expense");
        System.out.println("  4. Update Expense");
        System.out.println("  5. Delete Expense");
        System.out.println("  6. View Total Expenses");
        System.out.println("  7. Filter Expenses by Category");
        System.out.println("  8. Filter Expenses by Date Range");
        System.out.println("  9. Category-wise Expense Summary");
        System.out.println(" 10. Return to Main Menu");
        System.out.println("============================================");
    }

    private void handleAddExpense() {
        System.out.println("--- Add Expense ---");

        System.out.print("Enter Expense Category (e.g. Travel, Rent, Stationery): ");
        String category = scanner.nextLine().trim();

        System.out.print("Enter Description (optional, press Enter to skip): ");
        String description = scanner.nextLine().trim();
        if (description.isEmpty()) {
            description = null;
        }

        BigDecimal amount = readBigDecimal("Enter Expense Amount: ");
        LocalDate expenseDate = readDate("Enter Expense Date [YYYY-MM-DD] (press Enter for today): ", LocalDate.now());

        try {
            Expense expense = new Expense(category, description, amount, expenseDate);
            Expense saved = expenseService.addExpense(expense);

            System.out.println();
            System.out.println("Expense added successfully!");
            System.out.println("Generated Expense ID: " + saved.getId());
            System.out.println();

        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleViewAllExpenses() {
        System.out.println("--- All Expenses ---");
        try {
            List<Expense> expenses = expenseService.getAllExpenses();
            printExpenseTable(expenses);
        } catch (SQLException e) {
            System.out.println("[Database Error] Could not retrieve expenses: " + e.getMessage());
            System.out.println();
        }
    }

    private void handleSearchExpense() {
        System.out.println("--- Search Expense ---");
        System.out.print("Enter Expense ID: ");
        int id = toInt(scanner.nextLine().trim());

        if (id <= 0) {
            System.out.println("Invalid Expense ID.");
            System.out.println();
            return;
        }

        try {
            Expense expense = expenseService.getExpenseById(id);
            printExpenseDetails(expense);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleUpdateExpense() {
        System.out.println("--- Update Expense ---");

        if (!showExistingExpenses()) {
            return;
        }

        System.out.print("Enter Expense ID: ");
        int id = toInt(scanner.nextLine().trim());

        if (id <= 0) {
            System.out.println("Invalid Expense ID.");
            System.out.println();
            return;
        }

        try {
            Expense existing = expenseService.getExpenseById(id);
            System.out.println("(Press Enter to keep the current value)");

            System.out.print("New Category [" + existing.getCategory() + "]: ");
            String category = scanner.nextLine().trim();
            if (category.isEmpty()) {
                category = existing.getCategory();
            }

            String currentDesc = existing.getDescription() != null ? existing.getDescription() : "-";
            System.out.print("New Description [" + currentDesc + "]: ");
            String description = scanner.nextLine().trim();
            if (description.isEmpty()) {
                description = existing.getDescription();
            }

            BigDecimal amount = readOptionalBigDecimal(
                    "New Amount [" + money(existing.getAmount()) + "]: ",
                    existing.getAmount());

            LocalDate expenseDate = readDate(
                    "New Date [YYYY-MM-DD] [" + existing.getExpenseDate() + "]: ",
                    existing.getExpenseDate());

            Expense updated = new Expense(
                    id,
                    existing.getLenderId(),
                    category,
                    description,
                    amount,
                    expenseDate,
                    existing.getCreatedAt());

            expenseService.updateExpense(updated);
            System.out.println("Expense ID " + id + " updated successfully!");
            System.out.println();

        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleDeleteExpense() {
        System.out.println("--- Delete Expense ---");

        if (!showExistingExpenses()) {
            return;
        }

        System.out.print("Enter Expense ID: ");
        int id = toInt(scanner.nextLine().trim());

        if (id <= 0) {
            System.out.println("Invalid Expense ID.");
            System.out.println();
            return;
        }

        try {
            Expense expense = expenseService.getExpenseById(id);

            System.out.print("Delete Expense ID " + id + " (" + expense.getCategory()
                    + " - " + money(expense.getAmount()) + ")? (y/n): ");
            String confirm = scanner.nextLine().trim();

            if ("y".equalsIgnoreCase(confirm) || "yes".equalsIgnoreCase(confirm)) {
                boolean deleted = expenseService.deleteExpense(id);
                if (deleted) {
                    System.out.println("Expense ID " + id + " deleted successfully.");
                } else {
                    System.out.println("[Error] Could not delete Expense ID " + id + ".");
                }
            } else {
                System.out.println("Cancelled.");
            }
            System.out.println();

        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleViewTotalExpenses() {
        System.out.println("--- Total Expenses ---");
        try {
            BigDecimal total = expenseService.getTotalExpenses();
            System.out.println("Total Expenses for Your Account: " + money(total));
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] Could not calculate total expenses: " + e.getMessage());
            System.out.println();
        }
    }

    private void handleFilterByCategory() {
        System.out.println("--- Filter Expenses by Category ---");
        System.out.print("Enter Category: ");
        String category = scanner.nextLine().trim();
        try {
            List<Expense> expenses = expenseService.getExpensesByCategory(category);
            printExpenseTable(expenses);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleFilterByDateRange() {
        System.out.println("--- Filter Expenses by Date Range ---");
        LocalDate startDate = readDate("Enter Start Date [YYYY-MM-DD] (press Enter for today): ", LocalDate.now());
        LocalDate endDate = readDate("Enter End Date [YYYY-MM-DD] (press Enter for same date): ", startDate);

        try {
            List<Expense> expenses = expenseService.getExpensesByDateRange(startDate, endDate);
            printExpenseTable(expenses);
        } catch (IllegalArgumentException e) {
            System.out.println("[Error] " + e.getMessage());
            System.out.println();
        } catch (SQLException e) {
            System.out.println("[Database Error] " + e.getMessage());
            System.out.println();
        }
    }

    private void handleCategorySummary() {
        System.out.println("--- Category-wise Expense Summary ---");
        try {
            List<String[]> summary = expenseService.getCategorySummary();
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

    private boolean showExistingExpenses() {
        try {
            List<Expense> expenses = expenseService.getAllExpenses();
            if (expenses.isEmpty()) {
                System.out.println("No expenses found.");
                System.out.println();
                return false;
            }
            printExpenseTable(expenses);
            return true;
        } catch (SQLException e) {
            System.out.println("[Database Error] Could not load expenses: " + e.getMessage());
            System.out.println();
            return false;
        }
    }

    private void printExpenseTable(List<Expense> expenses) {
        if (expenses == null || expenses.isEmpty()) {
            System.out.println("No expenses found.");
            System.out.println();
            return;
        }

        System.out.println("+-----+--------------------+------------------------------+--------------+------------+");
        System.out.printf("| %-3s | %-18s | %-28s | %-12s | %-10s |%n",
                "ID", "Category", "Description", "Amount", "Date");
        System.out.println("+-----+--------------------+------------------------------+--------------+------------+");

        for (Expense e : expenses) {
            String desc = e.getDescription() != null && !e.getDescription().isEmpty() ? e.getDescription() : "-";
            System.out.printf("| %-3d | %-18s | %-28s | %-12s | %-10s |%n",
                    e.getId(),
                    shorten(e.getCategory(), 18),
                    shorten(desc, 28),
                    money(e.getAmount()),
                    e.getExpenseDate() != null ? e.getExpenseDate().toString() : "-");
        }

        System.out.println("+-----+--------------------+------------------------------+--------------+------------+");
        System.out.println("Total: " + expenses.size() + " expense(s)");
        System.out.println();
    }

    private void printExpenseDetails(Expense e) {
        System.out.println("============================================");
        System.out.println("              EXPENSE DETAILS               ");
        System.out.println("============================================");
        System.out.println("Expense ID   : " + e.getId());
        System.out.println("Category     : " + e.getCategory());
        System.out.println("Description  : " + (e.getDescription() != null && !e.getDescription().isEmpty()
                ? e.getDescription() : "-"));
        System.out.println("Amount       : " + money(e.getAmount()));
        System.out.println("Expense Date : " + (e.getExpenseDate() != null ? e.getExpenseDate() : "-"));
        System.out.println("Created At   : " + (e.getCreatedAt() != null ? e.getCreatedAt() : "-"));
        System.out.println("============================================");
        System.out.println();
    }

    private BigDecimal readBigDecimal(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            try {
                return new BigDecimal(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount. Please enter a numeric value (e.g. 500.00).");
            }
        }
    }

    private BigDecimal readOptionalBigDecimal(String prompt, BigDecimal currentValue) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                return currentValue;
            }
            try {
                return new BigDecimal(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount. Please enter a numeric value or press Enter to keep current.");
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
                System.out.println("Invalid date format. Please use YYYY-MM-DD.");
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
