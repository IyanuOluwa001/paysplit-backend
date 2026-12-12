package com.paysplit.income.repository;

import com.paysplit.income.entity.IncomeEvent;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncomeEventRepository extends JpaRepository<IncomeEvent, UUID> {
    Optional<IncomeEvent> findBySourceAndExternalReference(String source, String externalReference);
    Optional<IncomeEvent> findByIdAndUserId(UUID id, UUID userId);
    Page<IncomeEvent> findByUserId(UUID userId, Pageable pageable);
    long countBySourceAndExternalReference(String source, String externalReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from IncomeEvent i where i.id = :id and i.userId = :userId")
    Optional<IncomeEvent> lockByIdAndUserId(@Param("id") UUID id, @Param("userId") UUID userId);
}
