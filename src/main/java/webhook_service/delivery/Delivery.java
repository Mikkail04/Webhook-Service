package webhook_service.delivery;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "endpoint_id", nullable = false)
    private UUID endpointId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Delivery() {
    }

    public Delivery(UUID eventId, UUID endpointId) {
        Instant now = Instant.now();
        this.id = UUID.randomUUID();
        this.eventId = eventId;
        this.endpointId = endpointId;
        this.status = DeliveryStatus.PENDING;
        this.attemptCount = 0;
        this.nextAttemptAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markInFlight() {
        Instant now = Instant.now();
        this.status = DeliveryStatus.IN_FLIGHT;
        this.lockedAt = now;
        this.updatedAt = now;
    }

    public void markSucceeded() {
        this.status = DeliveryStatus.SUCCEEDED;
        this.attemptCount++;
        this.lockedAt = null;
        this.lastError = null;
        this.updatedAt = Instant.now();
    }

    public void scheduleRetry(Instant nextAttemptAt, String error) {
        this.status = DeliveryStatus.PENDING;
        this.attemptCount++;
        this.nextAttemptAt = nextAttemptAt;
        this.lockedAt = null;
        this.lastError = error;
        this.updatedAt = Instant.now();
    }

    public void markDead(String error) {
        this.status = DeliveryStatus.DEAD;
        this.attemptCount++;
        this.lockedAt = null;
        this.lastError = error;
        this.updatedAt = Instant.now();
    }

    public void requeue() {
        if (status != DeliveryStatus.DEAD) {
            throw new IllegalStateException("only DEAD deliveries can be requeued");
        }
        Instant now = Instant.now();
        this.status = DeliveryStatus.PENDING;
        this.attemptCount = 0;
        this.nextAttemptAt = now;
        this.lockedAt = null;
        this.updatedAt = now;
    }
}
