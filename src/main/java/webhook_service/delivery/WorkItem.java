package webhook_service.delivery;

import java.util.UUID;

public record WorkItem(UUID deliveryId, String url, String secret, String body) {

}
