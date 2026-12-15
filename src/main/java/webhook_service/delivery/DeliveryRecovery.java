
package webhook_service.delivery;
 
import java.time.Duration;
import java.time.Instant;
 
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
 
@Component
public class DeliveryRecovery {
 
    private static final Logger log = LoggerFactory.getLogger(DeliveryRecovery.class);
    private static final Duration STALE_AFTER = Duration.ofMinutes(5);
 
    private final DeliveryRepository deliveryRepository;
 
    public DeliveryRecovery(DeliveryRepository deliveryRepository) {
        this.deliveryRepository = deliveryRepository;
    }
 
    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void releaseStale() {
        int released = deliveryRepository.releaseStale(
                Instant.now().minus(STALE_AFTER), DeliveryProcessor.MAX_ATTEMPTS);
        if (released > 0) {
            log.warn("recovered {} stale in-flight deliveries", released);
        }
    }
}
