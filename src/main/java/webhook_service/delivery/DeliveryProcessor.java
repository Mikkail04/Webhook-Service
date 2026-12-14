package webhook_service.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;
import webhook_service.endpoint.Endpoint;
import webhook_service.endpoint.EndpointRepository;
import webhook_service.event.Event;
import webhook_service.event.EventRepository;

@Service
public class DeliveryProcessor {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository attemptRepository;
    private final EventRepository eventRepository;
    private final EndpointRepository endpointRepository;
    private final ObjectMapper objectMapper;

    public DeliveryProcessor(DeliveryRepository deliveryRepository,
            DeliveryAttemptRepository attemptRepository,
            EventRepository eventRepository,
            EndpointRepository endpointRepository,
            ObjectMapper objectMapper) {
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
        this.eventRepository = eventRepository;
        this.endpointRepository = endpointRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public List<WorkItem> claimBatch(int limit) {
        List<Delivery> claimed = deliveryRepository.claimDue(limit);
        List<WorkItem> items = new ArrayList<>();

        for (Delivery delivery : claimed) {
            delivery.markInFlight();

            Event event = eventRepository.findById(delivery.getEventId()).orElseThrow();
            Endpoint endpoint = endpointRepository.findById(delivery.getEndpointId()).orElseThrow();

            Map<String, Object> envelope = Map.of(
                    "id", event.getId(),
                    "type", event.getType(),
                    "payload", event.getPayload());
            String body = objectMapper.writeValueAsString(envelope);

            items.add(new WorkItem(delivery.getId(), endpoint.getUrl(), endpoint.getSecret(), body));
        }
        return items;
    }
}
