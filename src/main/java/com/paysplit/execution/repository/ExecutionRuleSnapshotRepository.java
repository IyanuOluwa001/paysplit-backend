package com.paysplit.execution.repository;

import com.paysplit.execution.entity.ExecutionRuleSnapshot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExecutionRuleSnapshotRepository extends JpaRepository<ExecutionRuleSnapshot, UUID> {
    List<ExecutionRuleSnapshot> findByExecutionIdOrderByPriorityAscCreatedAtAsc(UUID executionId);
}
