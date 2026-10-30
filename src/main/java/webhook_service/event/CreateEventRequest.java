package webhook_service.event;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateEventRequest(
        @NotBlank
        String type,

        @NotNull
        Map<String, Object> payload) {

}
