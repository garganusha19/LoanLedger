import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class Expense {

    private int id;
    private int lenderId;
    private String category;
    private String description;
    private BigDecimal amount;
    private LocalDate expenseDate;
    private LocalDateTime createdAt;

    public Expense() {
    }

    // Constructor for creating a new expense
    public Expense(int lenderId, String category, String description,
                   BigDecimal amount, LocalDate expenseDate) {
        this.lenderId = lenderId;
        this.category = category;
        this.description = description;
        this.amount = amount;
        this.expenseDate = expenseDate;
    }

    // Constructor without lenderId (lenderId is assigned by ExpenseService)
    public Expense(String category, String description, BigDecimal amount, LocalDate expenseDate) {
        this(0, category, description, amount, expenseDate);
    }

    // Constructor when loading from database
    public Expense(int id, int lenderId, String category, String description,
                   BigDecimal amount, LocalDate expenseDate, LocalDateTime createdAt) {
        this.id = id;
        this.lenderId = lenderId;
        this.category = category;
        this.description = description;
        this.amount = amount;
        this.expenseDate = expenseDate;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getLenderId() {
        return lenderId;
    }

    public void setLenderId(int lenderId) {
        this.lenderId = lenderId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getExpenseDate() {
        return expenseDate;
    }

    public void setExpenseDate(LocalDate expenseDate) {
        this.expenseDate = expenseDate;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Expense #" + id + " | " + category + " | " + amount + " | Date: " + expenseDate;
    }
}
