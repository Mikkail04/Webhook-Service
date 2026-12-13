package webhook_service.delivery;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class WebhookSender {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public SendResult send(String url, String body, String signature, UUID deliveryId) {
        long start = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-Signature", signature)
                    .header("X-Delivery-Id", deliveryId.toString())
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            return new SendResult(response.statusCode(), elapsedMs(start), null);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new SendResult(null, elapsedMs(start), "interrupted");
        } catch (Exception e) {
            return new SendResult(null, elapsedMs(start), e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
