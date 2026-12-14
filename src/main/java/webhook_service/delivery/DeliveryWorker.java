
package webhook_service.delivery;
 
import java.util.List;
 
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
 
@Component
public class DeliveryWorker {
 
    private static final Logger log = LoggerFactory.getLogger(DeliveryWorker.class);
    private static final int BATCH_SIZE = 10;
 
    private final DeliveryProcessor processor;
    private final HmacSigner signer;
    private final WebhookSender sender;
 
    public DeliveryWorker(DeliveryProcessor processor, HmacSigner signer, WebhookSender sender) {
        this.processor = processor;
        this.signer = signer;
        this.sender = sender;
    }
 
    @Scheduled(fixedDelay = 1000)
    public void poll() {
        List<WorkItem> items = processor.claimBatch(BATCH_SIZE);
 
        for (WorkItem item : items) {
            try {
                String signature = signer.sign(item.secret(), item.body());
                SendResult result = sender.send(item.url(), item.body(), signature, item.deliveryId());
                processor.recordResult(item.deliveryId(), result);
 
                log.info("delivery {} -> {} status={} latencyMs={} error={}",
                        item.deliveryId(), item.url(), result.statusCode(), result.latencyMs(), result.error());
            } catch (Exception e) {
                log.error("delivery {} failed unexpectedly", item.deliveryId(), e);
            }
        }
    }
}
