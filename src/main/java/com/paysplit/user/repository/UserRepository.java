package com.paysplit.user.repository;

import com.paysplit.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByNormalizedEmail(String normalizedEmail);
    Optional<User> findByVirtualAccountNumber(String virtualAccountNumber);
    boolean existsByNormalizedEmail(String normalizedEmail);
    boolean existsByVirtualAccountNumber(String virtualAccountNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(@Param("id") UUID id);
}
