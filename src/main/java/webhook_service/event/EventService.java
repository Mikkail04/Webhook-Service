package webhook_service.event;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import webhook_service.delivery.Delivery;
import webhook_service.delivery.DeliveryRepository;
import webhook_service.endpoint.EndpointRepository;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final DeliveryRepository deliveryRepository;
    private final EndpointRepository endpointRepository;

    public EventService(EventRepository eventRepository,
            DeliveryRepository deliveryRepository,
            EndpointRepository endpointRepository) {
        this.eventRepository = eventRepository;
        this.deliveryRepository = deliveryRepository;
        this.endpointRepository = endpointRepository;
    }

    @Transactional
    public CreateEventResult createEvent(String idempotencyKey, CreateEventRequest request) {
        Optional<Event> existing = eventRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Event event = existing.get();
            int deliveries = deliveryRepository.findByEventId(event.getId()).size();
            return new CreateEventResult(EventResponse.from(event, deliveries), false);
        }

        Event event = eventRepository.save(
                new Event(idempotencyKey, request.type(), request.payload()));

        List<Delivery> deliveries = endpointRepository.findByActiveTrue().stream()
                .map(endpoint -> new Delivery(event.getId(), endpoint.getId()))
                .toList();
        deliveryRepository.saveAll(deliveries);

        return new CreateEventResult(EventResponse.from(event, deliveries.size()), true);
    }

    @Transactional(readOnly = true)
    public Optional<CreateEventResult> findExisting(String idempotencyKey) {
        return eventRepository.findByIdempotencyKey(idempotencyKey)
                .map(event -> {
                    int deliveries = deliveryRepository.findByEventId(event.getId()).size();
                    return new CreateEventResult(EventResponse.from(event, deliveries), false);
                });
    }
}
