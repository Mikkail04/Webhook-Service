package webhook_service.delivery;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

public final class Backoff {

    private static final long BASE_SECONDS = 30;
    private static final long CAP_SECONDS = 3600;

    private Backoff() {
    }

    public static Duration delayAfter(int failedAttempts) {
        long exponential = BASE_SECONDS * (1L << Math.min(failedAttempts - 1, 20));
        long capped = Math.min(exponential, CAP_SECONDS);
        long half = capped / 2;
        long jittered = half + ThreadLocalRandom.current().nextLong(half + 1);
        return Duration.ofSeconds(jittered);
    }
}
