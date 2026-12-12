package com.paysplit.payment.repository;

import com.paysplit.payment.entity.PaymentAttempt;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {
    List<PaymentAttempt> findByPaymentIdOrderByAttemptNo(UUID paymentId);
    Optional<PaymentAttempt> findFirstByIdempotencyKey(String key);
}
