package com.rentora.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_reason", length = 300)
    private String suspendedReason;

    @Column(name = "terms_version", length = 20)
    private String termsVersion;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** The demo sandbox this fictional account belongs to; null for every real account. Set once, at creation. */
    @Column(name = "sandbox_id", updatable = false)
    private UUID sandboxId;

    protected User() {
        // for JPA
    }

    public User(String email, Instant now) {
        this.email = normalizeEmail(email);
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Emails are compared case-insensitively, so they are always stored trimmed and lower-cased. */
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public void recordLogin(Instant now) {
        this.lastLoginAt = now;
        this.updatedAt = now;
    }

    public void changeDisplayName(String displayName, Instant now) {
        this.displayName = displayName;
        this.updatedAt = now;
    }

    public void suspend(String reason, Instant now) {
        this.suspendedAt = now;
        this.suspendedReason = reason;
        this.updatedAt = now;
    }

    public void restore(Instant now) {
        this.suspendedAt = null;
        this.suspendedReason = null;
        this.updatedAt = now;
    }

    public void acceptTerms(String version, Instant now) {
        this.termsVersion = version;
        this.termsAcceptedAt = now;
        this.updatedAt = now;
    }

    /** Erases the personal data on the account; what others share with it (tenancy records) stays. */
    public void anonymise(Instant now) {
        this.email = "deleted-" + id + "@deleted.rentora.invalid";
        this.displayName = DELETED_NAME;
        this.lastLoginAt = null;
        this.deletedAt = now;
        this.updatedAt = now;
    }

    public static final String DELETED_NAME = "Deleted user";

    /** A fictional account in a demo sandbox (ADR 0018). */
    public static User sandbox(UUID sandboxId, String email, String displayName, Instant now) {
        User user = new User(email, now);
        user.sandboxId = sandboxId;
        user.displayName = displayName;
        return user;
    }

    public UUID getSandboxId() {
        return sandboxId;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isSuspended() {
        return suspendedAt != null;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public String getSuspendedReason() {
        return suspendedReason;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
