package webhook_service.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.sun.net.httpserver.HttpServer;

import webhook_service.endpoint.Endpoint;
import webhook_service.endpoint.EndpointRepository;
import webhook_service.event.Event;
import webhook_service.event.EventRepository;

@SpringBootTest(properties = "app.scheduling.enabled=false")
@Testcontainers
class DeliveryLifecycleTest {

    private static final String SECRET = "test-secret";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    DeliveryWorker worker;

    @Autowired
    DeliveryRecovery recovery;

    @Autowired
    HmacSigner signer;

    @Autowired
    DeliveryRepository deliveryRepository;

    @Autowired
    DeliveryAttemptRepository attemptRepository;

    @Autowired
    EventRepository eventRepository;

    @Autowired
    EndpointRepository endpointRepository;

    @Autowired
    DataSource dataSource;

    private JdbcTemplate jdbc;
    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> receivedSignature = new AtomicReference<>();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private volatile int responseCode = 200;

    @BeforeEach
    void setUp() throws IOException {
        jdbc = new JdbcTemplate(dataSource);
        attemptRepository.deleteAllInBatch();
        deliveryRepository.deleteAllInBatch();
        eventRepository.deleteAllInBatch();
        endpointRepository.deleteAllInBatch();

        requests.set(0);
        responseCode = 200;
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hook", exchange -> {
            requests.incrementAndGet();
            receivedSignature.set(exchange.getRequestHeaders().getFirst("X-Signature"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(responseCode, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private UUID seedDelivery() {
        String url = "http://localhost:" + server.getAddress().getPort() + "/hook";
        Endpoint endpoint = endpointRepository.save(new Endpoint(url, SECRET, "test"));
        Event event = eventRepository.save(new Event("key-" + UUID.randomUUID(), "test.event", Map.of("n", 1)));
        return deliveryRepository.save(new Delivery(event.getId(), endpoint.getId())).getId();
    }

    private void makeDueNow() {
        jdbc.update("UPDATE deliveries SET next_attempt_at = now()");
    }

    private Delivery reload(UUID id) {
        return deliveryRepository.findById(id).orElseThrow();
    }

    @Test
    void successfulDeliveryIsSignedAndMarkedSucceeded() {
        UUID id = seedDelivery();

        worker.poll();

        Delivery delivery = reload(id);
        assertEquals(DeliveryStatus.SUCCEEDED, delivery.getStatus());
        assertEquals(1, delivery.getAttemptCount());
        assertNull(delivery.getLockedAt());
        assertEquals(1, requests.get());
        assertEquals(signer.sign(SECRET, receivedBody.get()), receivedSignature.get());
        assertEquals(1, attemptRepository.findByDeliveryIdOrderByAttemptedAtAsc(id).size());
    }

    @Test
    void temporaryFailureIsRetriedAndThenSucceeds() {
        UUID id = seedDelivery();
        responseCode = 500;

        worker.poll();

        Delivery afterFailure = reload(id);
        assertEquals(DeliveryStatus.PENDING, afterFailure.getStatus());
        assertEquals(1, afterFailure.getAttemptCount());
        assertEquals("HTTP 500", afterFailure.getLastError());

        responseCode = 200;
        makeDueNow();
        worker.poll();

        Delivery afterRetry = reload(id);
        assertEquals(DeliveryStatus.SUCCEEDED, afterRetry.getStatus());
        assertEquals(2, afterRetry.getAttemptCount());
        assertNull(afterRetry.getLastError());
        assertEquals(2, requests.get());
    }

    @Test
    void persistentFailureEndsDeadAndIsNeverRetriedAgain() {
        UUID id = seedDelivery();
        responseCode = 500;

        for (int i = 0; i < DeliveryProcessor.MAX_ATTEMPTS; i++) {
            makeDueNow();
            worker.poll();
        }

        Delivery delivery = reload(id);
        assertEquals(DeliveryStatus.DEAD, delivery.getStatus());
        assertEquals(DeliveryProcessor.MAX_ATTEMPTS, delivery.getAttemptCount());
        assertEquals("HTTP 500", delivery.getLastError());
        assertEquals(DeliveryProcessor.MAX_ATTEMPTS, requests.get());
        assertEquals(DeliveryProcessor.MAX_ATTEMPTS, attemptRepository.findByDeliveryIdOrderByAttemptedAtAsc(id).size());

        makeDueNow();
        worker.poll();
        assertEquals(DeliveryProcessor.MAX_ATTEMPTS, requests.get());
    }

    @Test
    void staleInFlightDeliveryIsReturnedToTheQueue() {
        UUID id = seedDelivery();
        jdbc.update("UPDATE deliveries SET status = 'IN_FLIGHT', locked_at = now() - interval '10 minutes'");

        recovery.releaseStale();

        Delivery delivery = reload(id);
        assertEquals(DeliveryStatus.PENDING, delivery.getStatus());
        assertEquals(1, delivery.getAttemptCount());
        assertNull(delivery.getLockedAt());
    }

    @Test
    void freshInFlightDeliveryIsLeftAlone() {
        UUID id = seedDelivery();
        jdbc.update("UPDATE deliveries SET status = 'IN_FLIGHT', locked_at = now()");

        recovery.releaseStale();

        Delivery delivery = reload(id);
        assertEquals(DeliveryStatus.IN_FLIGHT, delivery.getStatus());
        assertEquals(0, delivery.getAttemptCount());
    }

    @Test
    void deliveryThatKeepsLosingItsWorkerEventuallyDies() {
        UUID id = seedDelivery();
        jdbc.update("UPDATE deliveries SET status = 'IN_FLIGHT', attempt_count = ?, locked_at = now() - interval '10 minutes'",
                DeliveryProcessor.MAX_ATTEMPTS - 1);

        recovery.releaseStale();

        assertEquals(DeliveryStatus.DEAD, reload(id).getStatus());
    }
}
