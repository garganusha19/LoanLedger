import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ExpenseService {

    private final int lenderId;
    private final AuditLogService auditLogService;

    public ExpenseService(int lenderId) {
        this.lenderId = lenderId;
        this.auditLogService = new AuditLogService(lenderId);
    }

    public ExpenseService() {
        this(0);
    }

    public int getLenderId() {
        return lenderId;
    }

    public Expense addExpense(Expense expense) throws SQLException {
        if (expense == null) {
            throw new IllegalArgumentException("Expense details cannot be empty.");
        }

        String category = validateCategory(expense.getCategory());
        String description = cleanDescription(expense.getDescription());
        BigDecimal amount = validateAmount(expense.getAmount());
        LocalDate expenseDate = validateDate(expense.getExpenseDate());

        expense.setLenderId(this.lenderId);
        expense.setCategory(category);
        expense.setDescription(description);
        expense.setAmount(amount);
        expense.setExpenseDate(expenseDate);

        String sql = "INSERT INTO expenses (lender_id, category, description, amount, expense_date) " +
                     "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, this.lenderId);
            ps.setString(2, category);
            ps.setString(3, description);
            ps.setBigDecimal(4, amount);
            ps.setDate(5, Date.valueOf(expenseDate));

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    expense.setId(keys.getInt(1));
                }
            }
        }

        auditLogService.logAction("EXPENSE_ADD",
                "Added Expense ID " + expense.getId() + " [" + category + "] Amount: " + amount);

        return expense;
    }

    public List<Expense> getAllExpenses() throws SQLException {
        List<Expense> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, category, description, amount, expense_date, created_at " +
                     "FROM expenses WHERE lender_id = ? ORDER BY expense_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readExpense(rs));
                }
            }
        }
        return list;
    }

    public Expense getExpenseById(int id) throws SQLException {
        if (id <= 0) {
            throw new IllegalArgumentException("Invalid Expense ID.");
        }

        String sql = "SELECT id, lender_id, category, description, amount, expense_date, created_at " +
                     "FROM expenses WHERE id = ? AND lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            ps.setInt(2, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return readExpense(rs);
                } else {
                    throw new IllegalArgumentException("Expense not found with ID: " + id);
                }
            }
        }
    }

    public void updateExpense(Expense expense) throws SQLException {
        if (expense == null) {
            throw new IllegalArgumentException("Expense details cannot be empty.");
        }

        // Enforce that the expense exists and belongs to the logged-in lender
        getExpenseById(expense.getId());

        String category = validateCategory(expense.getCategory());
        String description = cleanDescription(expense.getDescription());
        BigDecimal amount = validateAmount(expense.getAmount());
        LocalDate expenseDate = validateDate(expense.getExpenseDate());

        String sql = "UPDATE expenses SET category = ?, description = ?, amount = ?, expense_date = ? " +
                     "WHERE id = ? AND lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, category);
            ps.setString(2, description);
            ps.setBigDecimal(3, amount);
            ps.setDate(4, Date.valueOf(expenseDate));
            ps.setInt(5, expense.getId());
            ps.setInt(6, this.lenderId);

            ps.executeUpdate();
        }

        auditLogService.logAction("EXPENSE_UPDATE",
                "Updated Expense ID " + expense.getId() + " [" + category + "] Amount: " + amount);
    }

    public boolean deleteExpense(int id) throws SQLException {
        // Enforce that the expense exists and belongs to the logged-in lender
        Expense existing = getExpenseById(id);

        String sql = "DELETE FROM expenses WHERE id = ? AND lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            ps.setInt(2, this.lenderId);

            int rowsAffected = ps.executeUpdate();
            if (rowsAffected > 0) {
                auditLogService.logAction("EXPENSE_DELETE",
                        "Deleted Expense ID " + id + " [" + existing.getCategory() + "] Amount: " + existing.getAmount());
                return true;
            }
            return false;
        }
    }

    public List<Expense> getExpensesByCategory(String category) throws SQLException {
        String validCategory = validateCategory(category);
        List<Expense> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, category, description, amount, expense_date, created_at " +
                     "FROM expenses WHERE lender_id = ? AND LOWER(category) = LOWER(?) " +
                     "ORDER BY expense_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);
            ps.setString(2, validCategory);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readExpense(rs));
                }
            }
        }
        return list;
    }

    public List<Expense> getExpensesByDateRange(LocalDate startDate, LocalDate endDate) throws SQLException {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Start date and end date cannot be empty.");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date cannot be before start date.");
        }

        List<Expense> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, category, description, amount, expense_date, created_at " +
                     "FROM expenses WHERE lender_id = ? AND expense_date >= ? AND expense_date <= ? " +
                     "ORDER BY expense_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);
            ps.setDate(2, Date.valueOf(startDate));
            ps.setDate(3, Date.valueOf(endDate));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readExpense(rs));
                }
            }
        }
        return list;
    }

    public List<String[]> getCategorySummary() throws SQLException {
        List<String[]> list = new ArrayList<>();
        String sql = "SELECT category, COUNT(*) AS cnt, COALESCE(SUM(amount), 0.00) AS total " +
                     "FROM expenses WHERE lender_id = ? GROUP BY category ORDER BY total DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new String[]{
                            rs.getString("category"),
                            String.valueOf(rs.getInt("cnt")),
                            rs.getBigDecimal("total").setScale(2, RoundingMode.HALF_UP).toString()
                    });
                }
            }
        }
        return list;
    }

    public BigDecimal getTotalExpenses() throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0.00) AS total_amount FROM expenses WHERE lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    BigDecimal total = rs.getBigDecimal("total_amount");
                    if (total != null) {
                        return total.setScale(2, RoundingMode.HALF_UP);
                    }
                }
            }
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private String validateCategory(String category) {
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Expense category cannot be empty.");
        }
        String trimmed = category.trim();
        if (trimmed.length() > 50) {
            throw new IllegalArgumentException("Expense category cannot exceed 50 characters.");
        }
        return trimmed;
    }

    private String cleanDescription(String description) {
        if (description == null || description.trim().isEmpty()) {
            return "";
        }
        String trimmed = description.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("Expense description cannot exceed 255 characters.");
        }
        return trimmed;
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Expense amount must be greater than zero.");
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Expense amount must be greater than zero.");
        }
        return scaled;
    }

    private LocalDate validateDate(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("Expense date cannot be empty.");
        }
        return date;
    }

    private Expense readExpense(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        int rowLenderId = rs.getInt("lender_id");
        String category = rs.getString("category");
        String description = rs.getString("description");
        BigDecimal amount = rs.getBigDecimal("amount");

        LocalDate expenseDate = null;
        if (rs.getDate("expense_date") != null) {
            expenseDate = rs.getDate("expense_date").toLocalDate();
        }

        LocalDateTime createdAt = null;
        if (rs.getTimestamp("created_at") != null) {
            createdAt = rs.getTimestamp("created_at").toLocalDateTime();
        }

        return new Expense(id, rowLenderId, category, description, amount, expenseDate, createdAt);
    }
}
