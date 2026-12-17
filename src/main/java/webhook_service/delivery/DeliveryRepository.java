package webhook_service.delivery;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    List<Delivery> findByEventId(UUID eventId);

    long countByStatus(DeliveryStatus status);

    List<Delivery> findByStatus(DeliveryStatus status, Pageable pageable);

    @Query(value = """
            SELECT * FROM deliveries
            WHERE status = 'PENDING' AND next_attempt_at <= now()
            ORDER BY next_attempt_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Delivery> claimDue(@Param("limit") int limit);

    @Modifying
    @Query(value = """
            UPDATE deliveries
            SET attempt_count = attempt_count + 1,
                status = CASE WHEN attempt_count + 1 >= :maxAttempts THEN 'DEAD' ELSE 'PENDING' END,
                last_error = 'worker lost mid-delivery; recovered after timeout',
                locked_at = NULL,
                next_attempt_at = now(),
                updated_at = now()
            WHERE status = 'IN_FLIGHT' AND locked_at < :cutoff
            """, nativeQuery = true)
    int releaseStale(@Param("cutoff") Instant cutoff, @Param("maxAttempts") int maxAttempts);

}