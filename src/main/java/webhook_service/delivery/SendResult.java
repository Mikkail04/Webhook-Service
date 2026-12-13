package webhook_service.delivery;

public record SendResult(Integer statusCode, long latencyMs, String error) {

    public boolean isSuccess() {
        return statusCode != null && statusCode >= 200 && statusCode < 300;
    }
}
