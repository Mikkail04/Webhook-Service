package webhook_service.delivery;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;

@Component
public class DeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(DeliveryWorker.class);
    private static final int BATCH_SIZE = 10;

    private final DeliveryProcessor processor;
    private final HmacSigner signer;
    private final WebhookSender sender;
    private final MeterRegistry registry;

    public DeliveryWorker(DeliveryProcessor processor, HmacSigner signer, WebhookSender sender,
            MeterRegistry registry) {
        this.processor = processor;
        this.signer = signer;
        this.sender = sender;
        this.registry = registry;
    }

    @Scheduled(fixedDelay = 1000)
    public void poll() {
        List<WorkItem> items;
        do {
            items = processor.claimBatch(BATCH_SIZE);
            for (WorkItem item : items) {
                deliver(item);
            }
        } while (items.size() == BATCH_SIZE);
    }

    private void deliver(WorkItem item) {
        try {
            String signature = signer.sign(item.secret(), item.body());
            SendResult result = sender.send(item.url(), item.body(), signature, item.deliveryId());
            processor.recordResult(item.deliveryId(), result);

            registry.timer("webhook.send.latency").record(Duration.ofMillis(result.latencyMs()));
            registry.counter("webhook.send.total", "result", classify(result)).increment();

            log.info("delivery {} -> {} status={} latencyMs={} error={}",
                    item.deliveryId(), item.url(), result.statusCode(), result.latencyMs(), result.error());
        } catch (Exception e) {
            registry.counter("webhook.send.total", "result", "internal_error").increment();
            log.error("delivery {} failed unexpectedly", item.deliveryId(), e);
        }
    }

    private static String classify(SendResult result) {
        if (result.isSuccess()) {
            return "success";
        }
        return result.statusCode() != null ? "http_error" : "no_response";
    }
}