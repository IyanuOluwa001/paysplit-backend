package com.paysplit.user.dto;

import com.paysplit.user.entity.Role;
import com.paysplit.user.entity.User;
import com.paysplit.user.entity.VerificationStatus;
import java.time.Instant;
import java.util.UUID;

/** Never contains the password hash. */
public record UserResponse(UUID id, String firstName, String lastName, String email, Role role,
                           VerificationStatus verificationStatus, String virtualAccountNumber, Instant createdAt) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getRole(),
                u.getVerificationStatus(), u.getVirtualAccountNumber(), u.getCreatedAt());
    }
}
