package com.paysplit.destination.repository;

import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.entity.DestinationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every query takes the owner's id: there is no way to load someone else's destination by id alone. */
public interface DestinationRepository extends JpaRepository<Destination, UUID> {
    Optional<Destination> findByIdAndUserId(UUID id, UUID userId);
    Page<Destination> findByUserId(UUID userId, Pageable pageable);
    Page<Destination> findByUserIdAndStatus(UUID userId, DestinationStatus status, Pageable pageable);
    List<Destination> findByUserIdOrderByPriorityAscCreatedAtAsc(UUID userId);
    List<Destination> findByUserIdAndStatus(UUID userId, DestinationStatus status);
    boolean existsByUserIdAndAccountHash(UUID userId, String accountHash);
}
