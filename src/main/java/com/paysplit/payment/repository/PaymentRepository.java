package com.paysplit.payment.repository;

import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);

    Optional<Payment> findByIdAndUserId(UUID id, UUID userId);
    Optional<Payment> findByAllocationId(UUID allocationId);
    Optional<Payment> findByIdempotencyKey(String key);
    Page<Payment> findByUserId(UUID userId, Pageable pageable);
    Page<Payment> findByUserIdAndStatus(UUID userId, PaymentStatus status, Pageable pageable);
    List<Payment> findByExecutionId(UUID executionId);
    Page<Payment> findByManualReviewTrue(Pageable pageable);

    @Query("select p from Payment p where p.status in :statuses and p.updatedAt < :before")
    List<Payment> findOverdue(@Param("statuses") Collection<PaymentStatus> statuses, @Param("before") Instant before);
}
