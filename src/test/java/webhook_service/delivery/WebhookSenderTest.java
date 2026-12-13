package webhook_service.delivery;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

class WebhookSenderTest {

    private HttpServer server;
    private final WebhookSender sender = new WebhookSender();
    private final AtomicReference<String> receivedSignature = new AtomicReference<>();
    private final AtomicReference<String> receivedBody = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hook", exchange -> {
            receivedSignature.set(exchange.getRequestHeaders().getFirst("X-Signature"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/error", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String url() {
        return "http://localhost:" + server.getAddress().getPort() + "/hook";
    }

    @Test
    void successfulDeliverySendsBodyAndSignature() {
        SendResult result = sender.send(url(), "{\"a\":1}", "sig123", UUID.randomUUID());

        assertTrue(result.isSuccess());
        assertEquals(200, result.statusCode());
        assertNull(result.error());
        assertEquals("sig123", receivedSignature.get());
        assertEquals("{\"a\":1}", receivedBody.get());
    }

    @Test
    void serverErrorIsReportedWithStatusCode() {
        String errorUrl = "http://localhost:" + server.getAddress().getPort() + "/error";

        SendResult result = sender.send(errorUrl, "{}", "sig", UUID.randomUUID());

        assertEquals(500, result.statusCode());
        assertFalse(result.isSuccess());
        assertNull(result.error());
    }

    @Test
    void closedPortGivesErrorAndNoStatus() {
        String closedUrl = url();
        server.stop(0);

        SendResult result = sender.send(closedUrl, "{}", "sig", UUID.randomUUID());

        assertNull(result.statusCode());
        assertNotNull(result.error());
        assertFalse(result.isSuccess());
    }

    @Test
    void unknownDomainGivesErrorAndNoStatus() {
        SendResult result = sender.send(
                "http://this-domain-does-not-exist.invalid/hook", "{}", "sig", UUID.randomUUID());

        System.out.println("ERROR TEXT: " + result.error());

        assertNull(result.statusCode());
        assertNotNull(result.error());
        assertFalse(result.isSuccess());
    }
}
