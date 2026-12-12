package com.paysplit.execution.repository;

import com.paysplit.execution.entity.SplitExecution;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SplitExecutionRepository extends JpaRepository<SplitExecution, UUID> {
    Optional<SplitExecution> findByIdAndUserId(UUID id, UUID userId);
    Optional<SplitExecution> findByIncomeEventId(UUID incomeEventId);
    Page<SplitExecution> findByUserId(UUID userId, Pageable pageable);
    long countByIncomeEventId(UUID incomeEventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from SplitExecution e where e.id = :id")
    Optional<SplitExecution> lockById(@Param("id") UUID id);
}
