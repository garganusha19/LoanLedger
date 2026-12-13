import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class AuditLogService {

    private final int lenderId;

    public AuditLogService(int lenderId) {
        this.lenderId = lenderId;
    }

    public AuditLogService() {
        this(0);
    }

    public void logAction(String action, String description) {
        logAction(this.lenderId, action, description);
    }

    public void logAction(int targetLenderId, String action, String description) {
        if (targetLenderId <= 0 || action == null || action.trim().isEmpty()) {
            return;
        }

        String sql = "INSERT INTO audit_logs (lender_id, action, description) VALUES (?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, targetLenderId);
            ps.setString(2, action.trim());
            ps.setString(3, description != null ? description.trim() : "");
            ps.executeUpdate();

        } catch (SQLException e) {
            System.out.println("[Audit Warning] Could not record audit log: " + e.getMessage());
        }
    }

    public List<AuditLog> getRecentLogs(int limit) throws SQLException {
        List<AuditLog> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, action, description, action_date " +
                     "FROM audit_logs WHERE lender_id = ? " +
                     "ORDER BY action_date DESC, id DESC LIMIT ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);
            ps.setInt(2, limit);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readAuditLog(rs));
                }
            }
        }
        return list;
    }

    public List<AuditLog> getAllLogs() throws SQLException {
        List<AuditLog> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, action, description, action_date " +
                     "FROM audit_logs WHERE lender_id = ? " +
                     "ORDER BY action_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readAuditLog(rs));
                }
            }
        }
        return list;
    }

    public List<AuditLog> getLogsByAction(String action) throws SQLException {
        if (action == null || action.trim().isEmpty()) {
            throw new IllegalArgumentException("Action name cannot be empty.");
        }
        String normalized = action.trim().toUpperCase();
        if (!normalized.matches("^[A-Z_]{3,50}$")) {
            throw new IllegalArgumentException(
                    "Invalid action format. Use letters and underscores only (e.g. BORROWER_ADD).");
        }

        List<AuditLog> list = new ArrayList<>();
        String sql = "SELECT id, lender_id, action, description, action_date " +
                     "FROM audit_logs WHERE lender_id = ? AND action = ? " +
                     "ORDER BY action_date DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, this.lenderId);
            ps.setString(2, normalized);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readAuditLog(rs));
                }
            }
        }
        return list;
    }

    private AuditLog readAuditLog(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        int rowLenderId = rs.getInt("lender_id");
        String action = rs.getString("action");
        String description = rs.getString("description");

        LocalDateTime actionDate = null;
        if (rs.getTimestamp("action_date") != null) {
            actionDate = rs.getTimestamp("action_date").toLocalDateTime();
        }

        return new AuditLog(id, rowLenderId, action, description, actionDate);
    }
}

