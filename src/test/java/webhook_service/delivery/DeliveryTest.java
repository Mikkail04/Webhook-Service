package webhook_service.delivery;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;

class DeliveryTest {

    @Test
    void markSucceededClearsLockAndCountsAttempt() {
        Delivery delivery = new Delivery(UUID.randomUUID(), UUID.randomUUID());
        delivery.markInFlight();
        assertNotNull(delivery.getLockedAt());

        delivery.markSucceeded();

        assertEquals(DeliveryStatus.SUCCEEDED, delivery.getStatus());
        assertEquals(1, delivery.getAttemptCount());
        assertNull(delivery.getLockedAt());
    }

    @Test
    void scheduleRetryReturnsToPendingWithNewTime() {
        Delivery delivery = new Delivery(UUID.randomUUID(), UUID.randomUUID());
        delivery.markInFlight();
        assertNotNull(delivery.getLockedAt());

        Instant retryAt = Instant.now().plusSeconds(30);
        delivery.scheduleRetry(retryAt, "HTTP 500");

        assertEquals(DeliveryStatus.PENDING, delivery.getStatus());
        assertEquals(1, delivery.getAttemptCount());
        assertEquals(retryAt, delivery.getNextAttemptAt());
        assertEquals("HTTP 500", delivery.getLastError());
    }

    @Test
    void markDeadRecordsErrorAndReleasesLock() {
        Delivery delivery = new Delivery(UUID.randomUUID(), UUID.randomUUID());
        delivery.markInFlight();
        assertNotNull(delivery.getLockedAt());

        delivery.markDead("gave up");

        assertEquals(DeliveryStatus.DEAD, delivery.getStatus());
        assertEquals(1, delivery.getAttemptCount());
        assertNull(delivery.getLockedAt());
        assertEquals("gave up", delivery.getLastError());
    }
}
