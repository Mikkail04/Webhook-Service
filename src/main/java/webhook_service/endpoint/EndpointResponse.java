package webhook_service.endpoint;

import java.time.Instant;
import java.util.UUID;

public record EndpointResponse(
        UUID id,
        String url,
        String description,
        boolean active,
        Instant createdAt
        ) {

    public static EndpointResponse from(Endpoint endpoint) {
        return new EndpointResponse(
                endpoint.getId(),
                endpoint.getUrl(),
                endpoint.getDescription(),
                endpoint.isActive(),
                endpoint.getCreatedAt());
    }
}
