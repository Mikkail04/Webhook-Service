package webhook_service.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import webhook_service.endpoint.Endpoint;
import webhook_service.endpoint.EndpointRepository;
import webhook_service.event.Event;
import webhook_service.event.EventRepository;

@SpringBootTest(properties = "app.scheduling.enabled=false")
@Testcontainers
class ClaimConcurrencyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    DeliveryProcessor processor;

    @Autowired
    DeliveryRepository deliveryRepository;

    @Autowired
    DeliveryAttemptRepository attemptRepository;

    @Autowired
    EventRepository eventRepository;

    @Autowired
    EndpointRepository endpointRepository;

    @BeforeEach
    void resetData() {
        attemptRepository.deleteAllInBatch();
        deliveryRepository.deleteAllInBatch();
        eventRepository.deleteAllInBatch();
        endpointRepository.deleteAllInBatch();
    }

    @Test
    void concurrentWorkersNeverClaimTheSameDelivery() throws Exception {
        int total = 200;
        int workers = 8;

        Endpoint endpoint = endpointRepository.save(new Endpoint("http://localhost:9/hook", "secret", "test"));
        List<Delivery> deliveries = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            Event event = eventRepository.save(new Event("key-" + i, "test.event", Map.of("n", i)));
            deliveries.add(new Delivery(event.getId(), endpoint.getId()));
        }
        deliveryRepository.saveAll(deliveries);

        ConcurrentLinkedQueue<UUID> claimed = new ConcurrentLinkedQueue<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        List<Future<?>> futures = new ArrayList<>();

        for (int w = 0; w < workers; w++) {
            futures.add(pool.submit(() -> {
                start.await();
                while (true) {
                    List<WorkItem> items = processor.claimBatch(5);
                    if (items.isEmpty()) {
                        return null;
                    }
                    items.forEach(item -> claimed.add(item.deliveryId()));
                }
            }));
        }

        start.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(total, claimed.size());
        assertEquals(total, new HashSet<>(claimed).size());
    }
}
