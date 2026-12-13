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
    private final AuditLogService auditLogService;

    public PaymentService(int lenderId) {
        this.lenderId = lenderId;
        this.loanService = new LoanService(lenderId);
        this.auditLogService = new AuditLogService(lenderId);
    }

    public PaymentService() {
        this(0);
    }

    public int getLenderId() {
        return lenderId;
    }

    public Payment recordPayment(int loanId, int instalmentId, BigDecimal amount, LocalDate paymentDate,
                                 String paymentMethod, String referenceNumber, String notes) throws SQLException {
        if (instalmentId <= 0) {
            throw new IllegalArgumentException("Invalid Instalment ID.");
        }
        List<PaymentAllocation> single = new ArrayList<>();
        single.add(new PaymentAllocation(0, instalmentId, amount));
        return recordPayment(loanId, amount, paymentDate, paymentMethod, referenceNumber, notes, single);
    }

    public Payment recordPayment(int loanId, BigDecimal amount, LocalDate paymentDate,
                                 String paymentMethod, String referenceNumber, String notes,
                                 List<PaymentAllocation> manualAllocations) throws SQLException {
        if (loanId <= 0) {
            throw new IllegalArgumentException("Invalid Loan ID.");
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

        String loanSql = "SELECT id, outstanding_balance, status FROM loans WHERE id = ? AND lender_id = ? FOR UPDATE";
        String unpaidInstSql = "SELECT id, installment_number, amount_paid, outstanding_amount, status " +
                               "FROM instalments WHERE loan_id = ? AND outstanding_amount > 0 AND status <> 'PAID' " +
                               "ORDER BY installment_number ASC FOR UPDATE";
        String insertPaymentSql = "INSERT INTO payments " +
                "(lender_id, loan_id, receipt_number, payment_date, amount, payment_method, reference_number, notes) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String insertAllocSql = "INSERT INTO payment_allocations (payment_id, instalment_id, amount_allocated) " +
                "VALUES (?, ?, ?)";
        String updateInstSql = "UPDATE instalments SET amount_paid = ?, outstanding_amount = ?, status = ? " +
                "WHERE id = ? AND loan_id = ?";
        String updateLoanSql = "UPDATE loans SET outstanding_balance = ?, status = ? WHERE id = ? AND lender_id = ?";

        Payment savedPayment = null;
        boolean loanClosed = false;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                // 1. Verify loan exists, belongs to logged-in lender, and is active
                BigDecimal loanOutstanding;
                String loanStatus;
                try (PreparedStatement loanPs = conn.prepareStatement(loanSql)) {
                    loanPs.setInt(1, loanId);
                    loanPs.setInt(2, this.lenderId);
                    try (ResultSet rs = loanPs.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Loan not found with ID: " + loanId);
                        }
                        loanOutstanding = rs.getBigDecimal("outstanding_balance");
                        loanStatus = rs.getString("status");
                    }
                }

                if (!"active".equalsIgnoreCase(loanStatus)) {
                    throw new IllegalArgumentException(
                            "Payments can only be recorded for active loans. Current status: " + loanStatus);
                }
                if (loanOutstanding == null || loanOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("This loan is already fully paid.");
                }
                if (paymentAmount.compareTo(loanOutstanding) > 0) {
                    throw new IllegalArgumentException(
                            "Payment amount (" + paymentAmount + ") exceeds loan outstanding balance ("
                                    + loanOutstanding + ").");
                }

                // 2. Load unpaid instalments for this loan
                List<Instalment> unpaidInstalments = new ArrayList<>();
                try (PreparedStatement instPs = conn.prepareStatement(unpaidInstSql)) {
                    instPs.setInt(1, loanId);
                    try (ResultSet rs = instPs.executeQuery()) {
                        while (rs.next()) {
                            Instalment inst = new Instalment(
                                    rs.getInt("id"),
                                    loanId,
                                    rs.getInt("installment_number"),
                                    null,
                                    BigDecimal.ZERO,
                                    BigDecimal.ZERO,
                                    BigDecimal.ZERO,
                                    rs.getBigDecimal("amount_paid"),
                                    rs.getBigDecimal("outstanding_amount"),
                                    rs.getString("status")
                            );
                            unpaidInstalments.add(inst);
                        }
                    }
                }

                // 3. Determine allocations (manual or automatic oldest-first)
                List<PaymentAllocation> allocationsToSave = new ArrayList<>();
                if (manualAllocations != null && !manualAllocations.isEmpty()) {
                    if (unpaidInstalments.isEmpty()) {
                        throw new IllegalArgumentException("No unpaid instalments found for Loan ID " + loanId + ".");
                    }
                    BigDecimal totalAllocated = BigDecimal.ZERO;
                    for (PaymentAllocation alloc : manualAllocations) {
                        BigDecimal amt = alloc.getAmountAllocated();
                        if (amt == null || amt.compareTo(BigDecimal.ZERO) <= 0) {
                            throw new IllegalArgumentException("Allocation amount must be greater than zero.");
                        }
                        amt = amt.setScale(2, RoundingMode.HALF_UP);
                        Instalment target = findInstalmentById(unpaidInstalments, alloc.getInstalmentId());
                        if (target == null) {
                            throw new IllegalArgumentException(
                                    "Instalment ID " + alloc.getInstalmentId()
                                            + " is either already paid or does not belong to Loan ID " + loanId + ".");
                        }
                        BigDecimal instOut = target.getOutstandingAmount().setScale(2, RoundingMode.HALF_UP);
                        if (amt.compareTo(instOut) > 0) {
                            throw new IllegalArgumentException(
                                    "Allocation (" + amt + ") exceeds Instalment #" + target.getInstallmentNumber()
                                            + " outstanding balance (" + instOut + ").");
                        }
                        totalAllocated = totalAllocated.add(amt);
                        allocationsToSave.add(new PaymentAllocation(0, target.getId(), amt));
                    }
                    if (totalAllocated.compareTo(paymentAmount) > 0) {
                        throw new IllegalArgumentException(
                                "Total allocated (" + totalAllocated + ") cannot exceed payment amount (" + paymentAmount + ").");
                    }
                } else if (!unpaidInstalments.isEmpty()) {
                    BigDecimal remaining = paymentAmount;
                    for (Instalment inst : unpaidInstalments) {
                        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                            break;
                        }
                        BigDecimal instOut = inst.getOutstandingAmount().setScale(2, RoundingMode.HALF_UP);
                        BigDecimal toAlloc = remaining.min(instOut);
                        if (toAlloc.compareTo(BigDecimal.ZERO) > 0) {
                            allocationsToSave.add(new PaymentAllocation(0, inst.getId(), toAlloc));
                            remaining = remaining.subtract(toAlloc);
                        }
                    }
                }

                String receiptNumber = generateReceiptNumber();

                // 4. Insert into payments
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

                // 5. Insert allocations & update instalments
                if (!allocationsToSave.isEmpty()) {
                    try (PreparedStatement allocPs = conn.prepareStatement(insertAllocSql);
                         PreparedStatement updInstPs = conn.prepareStatement(updateInstSql)) {

                        for (PaymentAllocation alloc : allocationsToSave) {
                            Instalment target = findInstalmentById(unpaidInstalments, alloc.getInstalmentId());
                            BigDecimal allocAmt = alloc.getAmountAllocated();
                            BigDecimal currentPaid = target.getAmountPaid() != null ? target.getAmountPaid() : BigDecimal.ZERO;
                            BigDecimal currentOut = target.getOutstandingAmount();

                            if (allocAmt.compareTo(currentOut) > 0) {
                                throw new IllegalArgumentException(
                                        "Duplicate allocation exceeds remaining balance for Instalment #" + target.getInstallmentNumber());
                            }

                            BigDecimal newPaid = currentPaid.add(allocAmt).setScale(2, RoundingMode.HALF_UP);
                            BigDecimal newOut = currentOut.subtract(allocAmt).setScale(2, RoundingMode.HALF_UP);
                            String newStatus = (newOut.compareTo(BigDecimal.ZERO) == 0) ? "PAID" : "PARTIAL";

                            allocPs.setInt(1, paymentId);
                            allocPs.setInt(2, target.getId());
                            allocPs.setBigDecimal(3, allocAmt);
                            allocPs.executeUpdate();

                            updInstPs.setBigDecimal(1, newPaid);
                            updInstPs.setBigDecimal(2, newOut);
                            updInstPs.setString(3, newStatus);
                            updInstPs.setInt(4, target.getId());
                            updInstPs.setInt(5, loanId);
                            if (updInstPs.executeUpdate() != 1) {
                                throw new SQLException("Failed to update instalment balance.");
                            }

                            target.setAmountPaid(newPaid);
                            target.setOutstandingAmount(newOut);
                            target.setStatus(newStatus);
                        }
                    }
                }

                // 6. Update loan outstanding balance and auto-complete if 0
                BigDecimal newLoanOutstanding = loanOutstanding.subtract(paymentAmount).setScale(2, RoundingMode.HALF_UP);
                String newLoanStatus = "active";
                if (newLoanOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
                    newLoanOutstanding = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    newLoanStatus = "completed";
                    loanClosed = true;
                }

                try (PreparedStatement updLoanPs = conn.prepareStatement(updateLoanSql)) {
                    updLoanPs.setBigDecimal(1, newLoanOutstanding);
                    updLoanPs.setString(2, newLoanStatus);
                    updLoanPs.setInt(3, loanId);
                    updLoanPs.setInt(4, this.lenderId);
                    if (updLoanPs.executeUpdate() != 1) {
                        throw new SQLException("Failed to update loan outstanding balance.");
                    }
                }

                conn.commit();

                savedPayment = new Payment(paymentId, this.lenderId, loanId, receiptNumber, paymentDate,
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

        // Record audit logs only after transaction commit succeeds
        auditLogService.logAction("PAYMENT_RECORD",
                "Recorded payment " + savedPayment.getReceiptNumber() + " of " + paymentAmount +
                " via " + cleanMethod + " for Loan ID " + loanId);

        if (loanClosed) {
            auditLogService.logAction("LOAN_CLOSE",
                    "Loan ID " + loanId + " fully repaid and marked as completed.");
        }

        return savedPayment;
    }

    private Instalment findInstalmentById(List<Instalment> list, int instalmentId) {
        for (Instalment inst : list) {
            if (inst.getId() == instalmentId) {
                return inst;
            }
        }
        return null;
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
