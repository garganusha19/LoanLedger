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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PaymentService {

    private final int lenderId;
    private final LoanService loanService;

    public PaymentService(int lenderId) {
        this.lenderId = lenderId;
        this.loanService = new LoanService(lenderId);
    }

    public PaymentService() {
        this(0);
    }

    public int getLenderId() {
        return lenderId;
    }

    public Payment recordPayment(int loanId, int instalmentId, BigDecimal amount, LocalDate paymentDate,
                                 String paymentMethod, String referenceNumber, String notes) throws SQLException {
        if (loanId <= 0) {
            throw new IllegalArgumentException("Invalid Loan ID.");
        }
        if (instalmentId <= 0) {
            throw new IllegalArgumentException("Invalid Instalment ID.");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero.");
        }

        BigDecimal paymentAmount = amount.setScale(2, RoundingMode.HALF_UP);
        if (paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero.");
        }

        if (paymentDate == null) {
            throw new IllegalArgumentException("Payment date cannot be empty.");
        }
        if (paymentMethod == null || paymentMethod.trim().isEmpty()) {
            throw new IllegalArgumentException("Payment method cannot be empty.");
        }

        String cleanMethod = paymentMethod.trim();
        String cleanRef = (referenceNumber != null && !referenceNumber.trim().isEmpty())
                ? referenceNumber.trim() : null;
        String cleanNotes = (notes != null && !notes.trim().isEmpty())
                ? notes.trim() : null;

        String loanSql = "SELECT id, outstanding_balance FROM loans WHERE id = ? AND lender_id = ? FOR UPDATE";
        String instSql = "SELECT id, amount_paid, outstanding_amount, status FROM instalments WHERE id = ? AND loan_id = ? FOR UPDATE";
        String insertPaymentSql = "INSERT INTO payments " +
                "(lender_id, loan_id, receipt_number, payment_date, amount, payment_method, reference_number, notes) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String insertAllocSql = "INSERT INTO payment_allocations (payment_id, instalment_id, amount_allocated) " +
                "VALUES (?, ?, ?)";
        String updateInstSql = "UPDATE instalments SET amount_paid = ?, outstanding_amount = ?, status = ? " +
                "WHERE id = ? AND loan_id = ?";
        String updateLoanSql = "UPDATE loans SET outstanding_balance = ? WHERE id = ? AND lender_id = ?";

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                // 1 & 2. Verify loan exists and belongs to the logged-in lender
                BigDecimal loanOutstanding;
                try (PreparedStatement loanPs = conn.prepareStatement(loanSql)) {
                    loanPs.setInt(1, loanId);
                    loanPs.setInt(2, this.lenderId);
                    try (ResultSet rs = loanPs.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Loan not found with ID: " + loanId);
                        }
                        loanOutstanding = rs.getBigDecimal("outstanding_balance");
                    }
                }

                // 3. Verify instalment exists and belongs to the selected loan
                BigDecimal currentPaid;
                BigDecimal currentInstOutstanding;
                String currentStatus;
                try (PreparedStatement instPs = conn.prepareStatement(instSql)) {
                    instPs.setInt(1, instalmentId);
                    instPs.setInt(2, loanId);
                    try (ResultSet rs = instPs.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException(
                                    "Instalment ID " + instalmentId + " does not belong to Loan ID " + loanId + ".");
                        }
                        currentPaid = rs.getBigDecimal("amount_paid");
                        currentInstOutstanding = rs.getBigDecimal("outstanding_amount");
                        currentStatus = rs.getString("status");
                    }
                }

                // 4. Verify instalment has an outstanding balance
                if ("PAID".equalsIgnoreCase(currentStatus)
                        || currentInstOutstanding == null
                        || currentInstOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("This instalment is already fully paid.");
                }

                // 5 & 6. Verify payment amount does not exceed instalment or loan outstanding balance
                if (paymentAmount.compareTo(currentInstOutstanding) > 0) {
                    throw new IllegalArgumentException(
                            "Payment amount (" + paymentAmount + ") exceeds instalment outstanding amount ("
                                    + currentInstOutstanding + ").");
                }
                if (loanOutstanding == null || paymentAmount.compareTo(loanOutstanding) > 0) {
                    throw new IllegalArgumentException(
                            "Payment amount (" + paymentAmount + ") exceeds loan outstanding balance ("
                                    + loanOutstanding + ").");
                }

                if (currentPaid == null) {
                    currentPaid = BigDecimal.ZERO;
                }

                BigDecimal newAmountPaid = currentPaid.add(paymentAmount).setScale(2, RoundingMode.HALF_UP);
                BigDecimal newInstOutstanding = currentInstOutstanding.subtract(paymentAmount).setScale(2, RoundingMode.HALF_UP);
                String newInstStatus = (newInstOutstanding.compareTo(BigDecimal.ZERO) == 0) ? "PAID" : "PARTIAL";
                BigDecimal newLoanOutstanding = loanOutstanding.subtract(paymentAmount).setScale(2, RoundingMode.HALF_UP);

                if (newInstOutstanding.compareTo(BigDecimal.ZERO) < 0
                        || newLoanOutstanding.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Outstanding balance cannot become negative.");
                }

                String receiptNumber = generateReceiptNumber();

                // Step 1: Insert into payments
                int paymentId = 0;
                try (PreparedStatement payPs = conn.prepareStatement(insertPaymentSql, Statement.RETURN_GENERATED_KEYS)) {
                    payPs.setInt(1, this.lenderId);
                    payPs.setInt(2, loanId);
                    payPs.setString(3, receiptNumber);
                    payPs.setDate(4, Date.valueOf(paymentDate));
                    payPs.setBigDecimal(5, paymentAmount);
                    payPs.setString(6, cleanMethod);
                    if (cleanRef != null) {
                        payPs.setString(7, cleanRef);
                    } else {
                        payPs.setNull(7, Types.VARCHAR);
                    }
                    if (cleanNotes != null) {
                        payPs.setString(8, cleanNotes);
                    } else {
                        payPs.setNull(8, Types.VARCHAR);
                    }

                    payPs.executeUpdate();
                    try (ResultSet keys = payPs.getGeneratedKeys()) {
                        if (keys.next()) {
                            paymentId = keys.getInt(1);
                        }
                    }
                }

                if (paymentId <= 0) {
                    throw new SQLException("Failed to retrieve generated payment ID.");
                }

                // Step 2: Insert into payment_allocations
                try (PreparedStatement allocPs = conn.prepareStatement(insertAllocSql)) {
                    allocPs.setInt(1, paymentId);
                    allocPs.setInt(2, instalmentId);
                    allocPs.setBigDecimal(3, paymentAmount);
                    allocPs.executeUpdate();
                }

                // Steps 3, 4, 5: Update instalments.amount_paid, outstanding_amount, and status
                try (PreparedStatement updInstPs = conn.prepareStatement(updateInstSql)) {
                    updInstPs.setBigDecimal(1, newAmountPaid);
                    updInstPs.setBigDecimal(2, newInstOutstanding);
                    updInstPs.setString(3, newInstStatus);
                    updInstPs.setInt(4, instalmentId);
                    updInstPs.setInt(5, loanId);
                    if (updInstPs.executeUpdate() != 1) {
                        throw new SQLException("Failed to update instalment balance.");
                    }
                }

                // Step 6: Update loans.outstanding_balance
                try (PreparedStatement updLoanPs = conn.prepareStatement(updateLoanSql)) {
                    updLoanPs.setBigDecimal(1, newLoanOutstanding);
                    updLoanPs.setInt(2, loanId);
                    updLoanPs.setInt(3, this.lenderId);
                    if (updLoanPs.executeUpdate() != 1) {
                        throw new SQLException("Failed to update loan outstanding balance.");
                    }
                }

                conn.commit();

                return new Payment(paymentId, this.lenderId, loanId, receiptNumber, paymentDate,
                        paymentAmount, cleanMethod, cleanRef, cleanNotes, LocalDateTime.now());

            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                    // Connection is about to close
                }
            }
        }
    }

    public List<Payment> getAllPayments() throws SQLException {
        List<Payment> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, loan_id, receipt_number, payment_date, amount, " +
                     "payment_method, reference_number, notes, created_at " +
                     "FROM payments WHERE lender_id = ? ORDER BY payment_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readPayment(rs));
                }
            }
        }
        return list;
    }

    public List<Payment> getPaymentsByLoanId(int loanId) throws SQLException {
        // Verify that the loan exists and belongs to the logged-in lender
        loanService.getLoanById(loanId);

        List<Payment> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, loan_id, receipt_number, payment_date, amount, " +
                     "payment_method, reference_number, notes, created_at " +
                     "FROM payments WHERE loan_id = ? AND lender_id = ? ORDER BY payment_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, loanId);
            ps.setInt(2, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readPayment(rs));
                }
            }
        }
        return list;
    }

    public Payment getPaymentById(int paymentId) throws SQLException {
        String sql = "SELECT id, lender_id, loan_id, receipt_number, payment_date, amount, " +
                     "payment_method, reference_number, notes, created_at " +
                     "FROM payments WHERE id = ? AND lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, paymentId);
            ps.setInt(2, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return readPayment(rs);
                } else {
                    throw new IllegalArgumentException("Payment not found with ID: " + paymentId);
                }
            }
        }
    }

    public List<PaymentAllocation> getAllocationsByPaymentId(int paymentId) throws SQLException {
        List<PaymentAllocation> list = new ArrayList<>();
        String sql = "SELECT pa.id, pa.payment_id, pa.instalment_id, pa.amount_allocated " +
                     "FROM payment_allocations pa " +
                     "JOIN payments p ON pa.payment_id = p.id " +
                     "WHERE pa.payment_id = ? AND p.lender_id = ? " +
                     "ORDER BY pa.id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, paymentId);
            ps.setInt(2, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new PaymentAllocation(
                            rs.getInt("id"),
                            rs.getInt("payment_id"),
                            rs.getInt("instalment_id"),
                            rs.getBigDecimal("amount_allocated")
                    ));
                }
            }
        }
        return list;
    }

    private String generateReceiptNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String uniquePart = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "RCP-" + datePart + "-" + uniquePart;
    }

    private Payment readPayment(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        int rowLenderId = rs.getInt("lender_id");
        int loanId = rs.getInt("loan_id");
        String receiptNumber = rs.getString("receipt_number");

        LocalDate paymentDate = null;
        if (rs.getDate("payment_date") != null) {
            paymentDate = rs.getDate("payment_date").toLocalDate();
        }

        BigDecimal amount = rs.getBigDecimal("amount");
        String paymentMethod = rs.getString("payment_method");
        String referenceNumber = rs.getString("reference_number");
        String notes = rs.getString("notes");

        LocalDateTime createdAt = null;
        if (rs.getTimestamp("created_at") != null) {
            createdAt = rs.getTimestamp("created_at").toLocalDateTime();
        }

        return new Payment(id, rowLenderId, loanId, receiptNumber, paymentDate,
                amount, paymentMethod, referenceNumber, notes, createdAt);
    }
}
