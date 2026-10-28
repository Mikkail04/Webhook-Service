package webhook_service.endpoint;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/endpoints")
public class EndpointController {

    private final EndpointRepository endpointRepository;

    public EndpointController(EndpointRepository endpointRepository) {
        this.endpointRepository = endpointRepository;
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private static String generateSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateEndpointResponse create(@Valid @RequestBody CreateEndpointRequest request) {
        Endpoint endpoint = new Endpoint(request.url(), generateSecret(), request.description());
        Endpoint saved = endpointRepository.save(endpoint);
        return CreateEndpointResponse.from(saved);
    }

    @GetMapping
    public List<EndpointResponse> list() {
        return endpointRepository.findAll().stream()
            .map(EndpointResponse::from)
            .toList();
    }
}
