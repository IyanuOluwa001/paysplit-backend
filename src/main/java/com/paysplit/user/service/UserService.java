package com.paysplit.user.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.NotFoundException;
import com.paysplit.user.dto.UpdateProfileRequest;
import com.paysplit.user.entity.User;
import com.paysplit.user.entity.VerificationStatus;
import com.paysplit.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final AuditService audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public UserService(UserRepository users, AuditService audit, Clock clock) {
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public User get(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User"));
    }

    /**
     * Row-locks the user for the rest of the transaction. Used to serialise changes whose validity depends
     * on several rows (e.g. "active percentages total at most 100"), which a per-row lock cannot protect.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public User lock(UUID id) {
        return users.lockById(id).orElseThrow(() -> new NotFoundException("User"));
    }

    @Transactional(readOnly = true)
    public Optional<User> findByVirtualAccount(String number) {
        return users.findByVirtualAccountNumber(number);
    }

    @Transactional
    public User updateProfile(UUID id, UpdateProfileRequest req) {
        User user = get(id);
        user.rename(trim(req.firstName()), trim(req.lastName()), clock.instant());
        audit.record(id, AuditAction.PROFILE_UPDATED, "USER", id, null);
        return user;
    }

    @Transactional
    public User decideVerification(UUID adminId, UUID userId, VerificationStatus status, String reason) {
        if (status == VerificationStatus.PENDING) {
            throw new BusinessRuleException("INVALID_VERIFICATION_DECISION", "Decision must be VERIFIED or REJECTED");
        }
        User user = get(userId);
        VerificationStatus before = user.getVerificationStatus();
        user.setVerificationStatus(status, clock.instant());
        audit.record(adminId, AuditAction.VERIFICATION_CHANGED, "USER", userId,
                before + " -> " + status + (reason == null ? "" : " (" + reason + ")"));
        return user;
    }

    @Transactional(readOnly = true)
    public Page<User> list(Pageable pageable) {
        return users.findAll(pageable);
    }

    /** 10-digit simulated NUBAN-style number with a fixed "90" prefix; retried until unique. */
    public String newVirtualAccountNumber() {
        for (int i = 0; i < 20; i++) {
            String candidate = "90" + String.format("%08d", random.nextInt(100_000_000));
            if (!users.existsByVirtualAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not allocate a virtual account number");
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }
}
