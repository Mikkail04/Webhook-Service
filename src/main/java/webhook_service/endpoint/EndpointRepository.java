package webhook_service.endpoint;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EndpointRepository extends JpaRepository<Endpoint, UUID> {
    
}
