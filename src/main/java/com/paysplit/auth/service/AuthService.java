package com.paysplit.auth.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.auth.dto.RegisterRequest;
import com.paysplit.auth.dto.TokenResponse;
import com.paysplit.auth.entity.RefreshToken;
import com.paysplit.auth.repository.RefreshTokenRepository;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.config.SecurityProperties;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.user.entity.Role;
import com.paysplit.user.entity.User;
import com.paysplit.user.repository.UserRepository;
import com.paysplit.user.service.UserService;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Register, login, refresh with rotation and reuse detection, logout.
 *
 * Rotation: every refresh consumes the presented token and returns a new one in the same family.
 * Reuse detection: if an already-used or revoked token is presented, someone has a copy of it,
 * so the whole family is revoked and both the attacker and the user must log in again.
 */
@Service
public class AuthService {
    public static final String INVALID_CREDENTIALS = "Invalid email or password";
    // A real BCrypt hash, checked when the email is unknown so both paths take the same time (no user enumeration).
    private final String dummyHash;

    private final UserRepository users;
    private final UserService userService;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final LedgerService ledger;
    private final AuditService audit;
    private final SecurityProperties props;
    private final Clock clock;

    public AuthService(UserRepository users, UserService userService, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, AccessTokenService accessTokens, LedgerService ledger,
                       AuditService audit, SecurityProperties props, Clock clock) {
        this.users = users;
        this.userService = userService;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.ledger = ledger;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(TokenHasher.newToken());
    }

    @Transactional
    public User register(RegisterRequest req) {
        return createUser(req.firstName().trim(), req.lastName().trim(), req.email(), req.password(), Role.USER);
    }

    @Transactional
    public User createUser(String first, String last, String email, String rawPassword, Role role) {
        if (users.existsByNormalizedEmail(User.normalize(email))) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = users.save(new User(first, last, email, passwordEncoder.encode(rawPassword), role,
                userService.newVirtualAccountNumber(), clock.instant()));
        ledger.openUserAccounts(user.getId());
        audit.record(user.getId(), AuditAction.USER_REGISTERED, "USER", user.getId(), "role=" + role);
        return user;
    }

    @Transactional
    public TokenResponse login(String email, String password) {
        User user = users.findByNormalizedEmail(User.normalize(email)).orElse(null);
        boolean ok;
        if (user == null) {
            passwordEncoder.matches(password, dummyHash);
            ok = false;
        } else {
            ok = passwordEncoder.matches(password, user.getPasswordHash()) && user.isActive();
        }
        if (!ok) {
            audit.recordIndependently(user == null ? null : user.getId(), AuditAction.LOGIN_FAILED, "USER",
                    user == null ? null : user.getId(), user == null ? "unknown email" : "bad password or inactive");
            throw new BusinessRuleException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", INVALID_CREDENTIALS);
        }
        audit.record(user.getId(), AuditAction.LOGIN_SUCCEEDED, "USER", user.getId(), null);
        return issueTokens(user, UUID.randomUUID());
    }

    @Transactional(noRollbackFor = BusinessRuleException.class)
    public TokenResponse refresh(String rawToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens.findByHashForUpdate(TokenHasher.sha256(rawToken))
                .orElseThrow(AuthService::invalidRefresh);
        if (token.getUsedAt() != null) {
            // Reuse of an already-rotated token: assume theft and kill the family. Committed despite the exception.
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            audit.record(token.getUserId(), AuditAction.REFRESH_TOKEN_REUSE_DETECTED, "REFRESH_TOKEN_FAMILY",
                    token.getFamilyId(), null);
            throw invalidRefresh();
        }
        if (!token.isUsable(now)) {
            throw invalidRefresh();
        }
        User user = userService.get(token.getUserId());
        if (!user.isActive()) {
            throw invalidRefresh();
        }
        token.markUsed(now);
        return issueTokens(user, token.getFamilyId());
    }

    /** Revokes the presented token's whole family. Always succeeds, so it reveals nothing about the token. */
    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findByTokenHash(TokenHasher.sha256(rawToken)).ifPresent(t -> {
            refreshTokens.revokeFamily(t.getFamilyId(), clock.instant());
            audit.record(t.getUserId(), AuditAction.LOGOUT, "USER", t.getUserId(), null);
        });
    }

    private TokenResponse issueTokens(User user, UUID familyId) {
        Instant now = clock.instant();
        String raw = TokenHasher.newToken();
        refreshTokens.save(new RefreshToken(user.getId(), familyId, TokenHasher.sha256(raw), now,
                now.plus(props.refreshTokenTtl())));
        return new TokenResponse(accessTokens.issue(user), "Bearer", accessTokens.ttlSeconds(), raw);
    }

    private static BusinessRuleException invalidRefresh() {
        return new BusinessRuleException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                "Refresh token is invalid, expired or revoked. Log in again.");
    }
}
