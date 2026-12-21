package com.rentora.auth.token;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** A stored refresh token. Only the SHA-256 of the token value is kept. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "replaced_at")
    private Instant replacedAt;

    @Column(name = "replaced_by")
    private UUID replacedBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(length = 45)
    private String ip;

    protected RefreshToken() {
        // for JPA
    }

    public RefreshToken(
            UUID userId, UUID familyId, String tokenHash, Instant expiresAt, String userAgent, String ip, Instant now) {
        this.userId = userId;
        this.familyId = familyId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.userAgent = userAgent;
        this.ip = ip;
        this.createdAt = now;
    }

    /** Already rotated or revoked: presenting it again means a copy of the token exists somewhere. */
    public boolean isRetired() {
        return replacedAt != null || revokedAt != null;
    }

    /**
     * Rotated moments ago and not revoked: the same browser most likely sent two refreshes at once, or a
     * page navigation discarded the response carrying the new cookie. Not treated as theft.
     */
    public boolean wasJustReplaced(Instant now, Duration grace) {
        return revokedAt == null && replacedAt != null && now.isBefore(replacedAt.plus(grace));
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public void markReplacedBy(UUID newTokenId, Instant now) {
        this.replacedBy = newTokenId;
        this.replacedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getFamilyId() {
        return familyId;
    }
}
