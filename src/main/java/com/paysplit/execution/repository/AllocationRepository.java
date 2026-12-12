package com.paysplit.execution.repository;

import com.paysplit.execution.entity.Allocation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AllocationRepository extends JpaRepository<Allocation, UUID> {
    List<Allocation> findByExecutionIdOrderByCreatedAt(UUID executionId);
    Optional<Allocation> findByIdAndUserId(UUID id, UUID userId);
}
