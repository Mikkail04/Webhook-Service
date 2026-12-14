
package webhook_service.delivery;
 
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
 
class BackoffTest {
 
    private void assertWithin(int failedAttempts, long minSeconds, long maxSeconds) {
        for (int i = 0; i < 1000; i++) {
            long seconds = Backoff.delayAfter(failedAttempts).toSeconds();
            assertTrue(seconds >= minSeconds && seconds <= maxSeconds,
                    "attempt " + failedAttempts + " gave " + seconds + "s");
        }
    }
 
    @Test
    void firstFailureWaitsBetween15And30Seconds() {
        assertWithin(1, 15, 30);
    }
 
    @Test
    void delayDoublesWithEachFailure() {
        assertWithin(2, 30, 60);
        assertWithin(3, 60, 120);
        assertWithin(4, 120, 240);
    }
 
    @Test
    void delayIsCappedAtOneHour() {
        assertWithin(10, 1800, 3600);
        assertWithin(100, 1800, 3600);
    }
}
