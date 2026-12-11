import java.math.BigDecimal;

public class PaymentAllocation {

    private int id;
    private int paymentId;
    private int instalmentId;
    private BigDecimal amountAllocated;

    public PaymentAllocation() {
    }

    // Constructor for creating a new allocation
    public PaymentAllocation(int paymentId, int instalmentId, BigDecimal amountAllocated) {
        this.paymentId = paymentId;
        this.instalmentId = instalmentId;
        this.amountAllocated = amountAllocated;
    }

    // Constructor when loading from database
    public PaymentAllocation(int id, int paymentId, int instalmentId, BigDecimal amountAllocated) {
        this.id = id;
        this.paymentId = paymentId;
        this.instalmentId = instalmentId;
        this.amountAllocated = amountAllocated;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(int paymentId) {
        this.paymentId = paymentId;
    }

    public int getInstalmentId() {
        return instalmentId;
    }

    public void setInstalmentId(int instalmentId) {
        this.instalmentId = instalmentId;
    }

    public BigDecimal getAmountAllocated() {
        return amountAllocated;
    }

    public void setAmountAllocated(BigDecimal amountAllocated) {
        this.amountAllocated = amountAllocated;
    }

    @Override
    public String toString() {
        return "Allocation #" + id + " | Payment #" + paymentId
                + " | Instalment #" + instalmentId + " | Amount: " + amountAllocated;
    }
}
