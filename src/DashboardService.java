import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class DashboardService {

    private final int lenderId;

    public DashboardService(int lenderId) {
        this.lenderId = lenderId;
    }

    public int getBorrowerCount() throws SQLException {
        String sql = "SELECT COUNT(*) FROM borrowers WHERE lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public BigDecimal[] getLoanOverview() throws SQLException {
        // [activeLoans, completedLoans, totalDisbursed, outstandingBalance]
        String sql = "SELECT " +
                     "COALESCE(SUM(CASE WHEN status = 'active' THEN 1 ELSE 0 END), 0) AS active_cnt, " +
                     "COALESCE(SUM(CASE WHEN status = 'completed' THEN 1 ELSE 0 END), 0) AS completed_cnt, " +
                     "COALESCE(SUM(principal), 0.00) AS total_disbursed, " +
                     "COALESCE(SUM(outstanding_balance), 0.00) AS total_outstanding " +
                     "FROM loans WHERE lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new BigDecimal[]{
                            rs.getBigDecimal("active_cnt"),
                            rs.getBigDecimal("completed_cnt"),
                            rs.getBigDecimal("total_disbursed"),
                            rs.getBigDecimal("total_outstanding")
                    };
                }
            }
        }
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    public BigDecimal getTotalCollected() throws SQLException {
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

    public int[] getInstalmentOverview() throws SQLException {
        // [pending, partial, overdue, upcoming]
        String sql = "SELECT " +
                     "COALESCE(SUM(CASE WHEN i.outstanding_amount > 0 AND i.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.outstanding_amount > 0 AND i.status = 'PARTIAL' THEN 1 ELSE 0 END), 0) AS partial_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.due_date < CURRENT_DATE AND i.outstanding_amount > 0 AND i.status <> 'PAID' THEN 1 ELSE 0 END), 0) AS overdue_cnt, " +
                     "COALESCE(SUM(CASE WHEN i.due_date >= CURRENT_DATE AND i.due_date <= DATE_ADD(CURRENT_DATE, INTERVAL 1 MONTH) " +
                     "AND i.outstanding_amount > 0 AND i.status <> 'PAID' THEN 1 ELSE 0 END), 0) AS upcoming_cnt " +
                     "FROM instalments i JOIN loans l ON i.loan_id = l.id WHERE l.lender_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new int[]{
                            rs.getInt("pending_cnt"),
                            rs.getInt("partial_cnt"),
                            rs.getInt("overdue_cnt"),
                            rs.getInt("upcoming_cnt")
                    };
                }
            }
        }
        return new int[]{0, 0, 0, 0};
    }

    public List<String[]> getRecentPayments(int limit) throws SQLException {
        List<String[]> list = new ArrayList<>();
        String sql = "SELECT p.receipt_number, p.payment_date, p.amount, p.payment_method, b.full_name " +
                     "FROM payments p JOIN loans l ON p.loan_id = l.id " +
                     "LEFT JOIN borrowers b ON l.borrower_id = b.id " +
                     "WHERE p.lender_id = ? ORDER BY p.payment_date DESC, p.id DESC LIMIT ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, this.lenderId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new String[]{
                            rs.getString("receipt_number"),
                            rs.getDate("payment_date").toString(),
                            rs.getBigDecimal("amount").toString(),
                            rs.getString("payment_method"),
                            rs.getString("full_name") != null ? rs.getString("full_name") : "-"
                    });
                }
            }
        }
        return list;
    }
}
