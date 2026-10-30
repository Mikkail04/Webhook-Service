package webhook_service.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record EventResponse(
        UUID id,
        String type,
        Map<String, Object> payload,
        Instant createdAt,
        int deliveries
        ) {

    public static EventResponse from(Event event, int deliveries) {
        return new EventResponse(
                event.getId(),
                event.getType(),
                event.getPayload(),
                event.getCreatedAt(),
                deliveries
        );
    }
}

