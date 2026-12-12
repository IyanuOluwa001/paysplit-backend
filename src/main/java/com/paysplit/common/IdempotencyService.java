package com.paysplit.common;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotency-Key support for create-style POSTs. The first request with a key claims it (unique row)
 * and stores the id of what it created, in the same transaction. A retry with the same key and the same
 * body gets the same resource back; the same key with a different body is refused.
 */
@Service
public class IdempotencyService {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public IdempotencyService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Returns the id of the existing resource for this key, or runs create and remembers its result. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID execute(UUID userId, String scope, String key, String requestFingerprint, Supplier<UUID> create) {
        if (key == null || key.isBlank()) {
            return create.get();
        }
        if (key.length() > 100) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key is too long");
        }
        String hash = com.paysplit.auth.service.TokenHasher.sha256(requestFingerprint);
        UUID rowId = UUID.randomUUID();
        // A concurrent request with the same key blocks here until the first one commits, then sees the row.
        int claimed = jdbc.update("""
                INSERT INTO idempotency_keys (id, user_id, scope, idem_key, request_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (user_id, scope, idem_key) DO NOTHING
                """, rowId, userId, scope, key, hash, Timestamp.from(clock.instant()));
        if (claimed == 0) {
            List<Object[]> rows = jdbc.query("SELECT request_hash, resource_id FROM idempotency_keys "
                            + "WHERE user_id = ? AND scope = ? AND idem_key = ?",
                    (rs, i) -> new Object[] {rs.getString(1), rs.getObject(2, UUID.class)}, userId, scope, key);
            Object[] row = rows.getFirst();
            if (!hash.equals(row[0])) {
                throw new BusinessRuleException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                        "This Idempotency-Key was already used with a different request body");
            }
            return Optional.ofNullable((UUID) row[1]).orElseThrow(() -> new BusinessRuleException(HttpStatus.CONFLICT,
                    "REQUEST_IN_PROGRESS", "A request with this Idempotency-Key is still being processed"));
        }
        UUID created = create.get();
        jdbc.update("UPDATE idempotency_keys SET resource_id = ? WHERE id = ?", created, rowId);
        return created;
    }
}
