package webhook_service.delivery;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/deliveries")
public class DeliveryController {

    private static final PageRequest LATEST_100 =
            PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"));

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository attemptRepository;

    public DeliveryController(DeliveryRepository deliveryRepository,
            DeliveryAttemptRepository attemptRepository) {
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
    }

    @GetMapping
    public List<DeliveryResponse> list(@RequestParam(required = false) DeliveryStatus status) {
        List<Delivery> deliveries = status == null
                ? deliveryRepository.findAll(LATEST_100).getContent()
                : deliveryRepository.findByStatus(status, LATEST_100);
        return deliveries.stream().map(DeliveryResponse::from).toList();
    }

    @GetMapping("/{id}/attempts")
    public List<DeliveryAttemptResponse> attempts(@PathVariable UUID id) {
        if (!deliveryRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return attemptRepository.findByDeliveryIdOrderByAttemptedAtAsc(id).stream()
                .map(DeliveryAttemptResponse::from)
                .toList();
    }

    @PostMapping("/{id}/retry")
    public DeliveryResponse retry(@PathVariable UUID id) {
        Delivery delivery = deliveryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        try {
            delivery.requeue();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return DeliveryResponse.from(deliveryRepository.save(delivery));
    }
}