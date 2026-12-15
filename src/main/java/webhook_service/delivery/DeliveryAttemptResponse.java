package webhook_service.delivery;

import java.time.Instant;

public record DeliveryAttemptResponse(
        Long id,
        Instant attemptedAt,
        Integer statusCode,
        Integer latencyMs,
        String error) {

    public static DeliveryAttemptResponse from(DeliveryAttempt attempt) {
        return new DeliveryAttemptResponse(
                attempt.getId(),
                attempt.getAttemptedAt(),
                attempt.getStatusCode(),
                attempt.getLatencyMs(),
                attempt.getError());
    }
}