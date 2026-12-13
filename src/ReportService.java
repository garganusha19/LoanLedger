import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class ReportService {

    private final int lenderId;

    public ReportService(int lenderId) {
        this.lenderId = lenderId;
    }

    public int getTotalBorrowers() throws SQLException {
        String sql = "SELECT COUNT(*) FROM borrowers WHERE lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public BigDecimal[] getLoanSummary() throws SQLException {
        // [totalLoans, activeLoans, completedLoans, totalDisbursed, outstandingBalance, totalExpectedInterest]
        String sql = "SELECT " +
                     "COUNT(*) AS total_loans, " +
                     "COALESCE(SUM(CASE WHEN status = 'active' THEN 1 ELSE 0 END), 0) AS active_loans, " +
                     "COALESCE(SUM(CASE WHEN status = 'completed' THEN 1 ELSE 0 END), 0) AS completed_loans, " +
                     "COALESCE(SUM(principal), 0.00) AS total_disbursed, " +
                     "COALESCE(SUM(outstanding_balance), 0.00) AS outstanding_balance, " +
                     "COALESCE(SUM(total_interest), 0.00) AS total_interest " +
                     "FROM loans WHERE lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new BigDecimal[]{
                            rs.getBigDecimal("total_loans"),
                            rs.getBigDecimal("active_loans"),
                            rs.getBigDecimal("completed_loans"),
                            rs.getBigDecimal("total_disbursed"),
                            rs.getBigDecimal("outstanding_balance"),
                            rs.getBigDecimal("total_interest")
                    };
                }
            }
        }
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    public int getOverdueLoansCount() throws SQLException {
        String sql = "SELECT COUNT(DISTINCT l.id) FROM loans l " +
                     "LEFT JOIN instalments i ON l.id = i.loan_id " +
                     "WHERE l.lender_id = ? AND l.status = 'active' AND (" +
                     "  (l.due_date < CURRENT_DATE AND l.outstanding_balance > 0) OR " +
                     "  (i.due_date < CURRENT_DATE AND i.outstanding_amount > 0 AND i.status <> 'PAID')" +
                     ")";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public BigDecimal getTotalPaymentsCollected() throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0.00) FROM payments WHERE lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBigDecimal(1) != null ? rs.getBigDecimal(1) : BigDecimal.ZERO;
            }
        }
    }

    public BigDecimal getTotalExpenses() throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0.00) FROM expenses WHERE lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBigDecimal(1) != null ? rs.getBigDecimal(1) : BigDecimal.ZERO;
            }
        }
    }

    public BigDecimal[] getInstalmentSummary() throws SQLException {
        // [pendingCount, partialCount, overdueCount, overdueAmount]
        String sql = "SELECT " +
                     "COALESCE(SUM(CASE WHEN i.outstanding_amount > 0 AND i.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.outstanding_amount > 0 AND i.status = 'PARTIAL' THEN 1 ELSE 0 END), 0) AS partial_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.due_date < CURRENT_DATE AND i.outstanding_amount > 0 AND i.status <> 'PAID' THEN 1 ELSE 0 END), 0) AS overdue_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.due_date < CURRENT_DATE AND i.outstanding_amount > 0 AND i.status <> 'PAID' THEN i.outstanding_amount ELSE 0 END), 0.00) AS overdue_amt " +
                     "FROM instalments i JOIN loans l ON i.loan_id = l.id WHERE l.lender_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new BigDecimal[]{
                            rs.getBigDecimal("pending_cnt"),
                            rs.getBigDecimal("partial_cnt"),
                            rs.getBigDecimal("overdue_cnt"),
                            rs.getBigDecimal("overdue_amt")
                    };
                }
            }
        }
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    public List<String[]> getPaymentMethodSummary() throws SQLException {
        List<String[]> list = new ArrayList<>();
        String sql = "SELECT payment_method, COUNT(*) AS cnt, COALESCE(SUM(amount), 0.00) AS total " +
                     "FROM payments WHERE lender_id = ? GROUP BY payment_method ORDER BY total DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new String[]{
                            rs.getString("payment_method"),
                            String.valueOf(rs.getInt("cnt")),
                            rs.getBigDecimal("total").toString()
                    });
                }
            }
        }
        return list;
    }

    public List<String[]> getExpenseCategorySummary() throws SQLException {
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
                            rs.getBigDecimal("total").toString()
                    });
                }
            }
        }
        return list;
    }

    public List<String[]> getOverdueInstalmentsDetail() throws SQLException {
        List<String[]> list = new ArrayList<>();
        String sql = "SELECT l.id AS loan_id, b.full_name, b.phone, i.installment_number, i.due_date, i.outstanding_amount, i.status " +
                     "FROM instalments i " +
                     "JOIN loans l ON i.loan_id = l.id " +
                     "LEFT JOIN borrowers b ON l.borrower_id = b.id " +
                     "WHERE l.lender_id = ? AND i.due_date < CURRENT_DATE AND i.outstanding_amount > 0 AND i.status <> 'PAID' " +
                     "ORDER BY i.due_date ASC, l.id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new String[]{
                            String.valueOf(rs.getInt("loan_id")),
                            rs.getString("full_name") != null ? rs.getString("full_name") : "-",
                            rs.getString("phone") != null ? rs.getString("phone") : "-",
                            String.valueOf(rs.getInt("installment_number")),
                            rs.getDate("due_date").toString(),
                            rs.getBigDecimal("outstanding_amount").toString(),
                            rs.getString("status")
                    });
                }
            }
        }
        return list;
    }
}
