package com.paysplit.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id
    private UUID id;
    @Column(nullable = false)
    private String firstName;
    @Column(nullable = false)
    private String lastName;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String normalizedEmail;
    @Column(nullable = false)
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus verificationStatus;
    @Column(nullable = false)
    private String virtualAccountNumber;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    /** Optimistic locking: two concurrent updates cannot silently overwrite each other. */
    @Version
    private Long version;

    protected User() {}

    public User(String firstName, String lastName, String email, String passwordHash, Role role,
                String virtualAccountNumber, Instant now) {
        this.id = UUID.randomUUID();
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email.trim();
        this.normalizedEmail = normalize(email);
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = UserStatus.ACTIVE;
        this.verificationStatus = VerificationStatus.PENDING;
        this.virtualAccountNumber = virtualAccountNumber;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public void rename(String firstName, String lastName, Instant now) {
        if (firstName != null) this.firstName = firstName;
        if (lastName != null) this.lastName = lastName;
        this.updatedAt = now;
    }

    public void setVerificationStatus(VerificationStatus status, Instant now) {
        this.verificationStatus = status;
        this.updatedAt = now;
    }

    public boolean isActive() { return status == UserStatus.ACTIVE; }
    public UUID getId() { return id; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getNormalizedEmail() { return normalizedEmail; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public UserStatus getStatus() { return status; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public String getVirtualAccountNumber() { return virtualAccountNumber; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
