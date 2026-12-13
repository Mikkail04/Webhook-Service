package webhook_service.delivery;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_attempts")
public class DeliveryAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "error")
    private String error;     

    protected DeliveryAttempt() {
    }

    public DeliveryAttempt(UUID deliveryId, SendResult result) {
        this.deliveryId = deliveryId;
        this.attemptedAt = Instant.now();
        this.statusCode = result.statusCode();
        this.latencyMs = (int) result.latencyMs();
        this.error = result.error();
    }
    
    public Long getId() {return id;}
    public UUID getDeliveryId() {return deliveryId;}
    public Instant getAttemptedAt() {return attemptedAt;}
    public Integer getStatusCode() {return statusCode;}
    public Integer getLatencyMs() {return latencyMs;}
    public String getError() {return error;}
}
