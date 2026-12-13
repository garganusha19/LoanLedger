import java.time.LocalDateTime;

public class AuditLog {

    private int id;
    private int lenderId;
    private String action;
    private String description;
    private LocalDateTime actionDate;

    public AuditLog(int lenderId, String action, String description) {
        this.lenderId = lenderId;
        this.action = action;
        this.description = description;
    }

    public AuditLog(int id, int lenderId, String action, String description, LocalDateTime actionDate) {
        this.id = id;
        this.lenderId = lenderId;
        this.action = action;
        this.description = description;
        this.actionDate = actionDate;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getLenderId() { return lenderId; }
    public void setLenderId(int lenderId) { this.lenderId = lenderId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public LocalDateTime getActionDate() { return actionDate; }
    public void setActionDate(LocalDateTime actionDate) { this.actionDate = actionDate; }
}

