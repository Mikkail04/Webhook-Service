package webhook_service.endpoint;

import java.time.Instant;
import java.util.UUID;

public record CreateEndpointResponse(
        UUID id,
        String url,
        String description,
        boolean active,
        Instant createdAt,
        String secret) {

        public static CreateEndpointResponse from(Endpoint endpoint) {
            return new CreateEndpointResponse(
                endpoint.getId(),
                endpoint.getUrl(),
                endpoint.getDescription(),
                endpoint.isActive(),
                endpoint.getCreatedAt(),
                endpoint.getSecret());
        }
}
