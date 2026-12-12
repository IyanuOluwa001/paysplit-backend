package com.paysplit.auth.service;

import com.paysplit.user.entity.Role;
import com.paysplit.user.entity.User;
import com.paysplit.user.entity.VerificationStatus;
import com.paysplit.user.repository.UserRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first ADMIN from ADMIN_EMAIL / ADMIN_PASSWORD if it does not exist yet. */
@Component
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final AuthService auth;
    private final UserRepository users;
    private final Clock clock;
    private final String email;
    private final String password;

    public AdminBootstrap(AuthService auth, UserRepository users, Clock clock,
                          @Value("${paysplit.bootstrap.admin-email:}") String email,
                          @Value("${paysplit.bootstrap.admin-password:}") String password) {
        this.auth = auth;
        this.users = users;
        this.clock = clock;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (users.existsByNormalizedEmail(User.normalize(email))) {
            return;
        }
        User admin = auth.createUser("PaySplit", "Admin", email, password, Role.ADMIN);
        admin.setVerificationStatus(VerificationStatus.VERIFIED, clock.instant());
        log.info("Bootstrap admin account created");
    }
}
