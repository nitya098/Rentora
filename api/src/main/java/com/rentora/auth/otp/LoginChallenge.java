package com.rentora.auth.otp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One "email me a login code" request. Only an HMAC of the code is stored. */
@Entity
@Table(name = "login_challenges")
public class LoginChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @Column(name = "requested_ip", length = 45)
    private String requestedIp;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LoginChallenge() {
        // for JPA
    }

    public LoginChallenge(String email, String codeHash, Instant expiresAt, String requestedIp, Instant now) {
        this.email = email;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.requestedIp = requestedIp;
        this.createdAt = now;
    }

    /** Can this challenge still accept a guess? */
    public boolean isUsable(Instant now, int maxAttempts) {
        return consumedAt == null && invalidatedAt == null && attempts < maxAttempts && now.isBefore(expiresAt);
    }

    public void recordFailedAttempt() {
        attempts++;
    }

    public void consume(Instant now) {
        consumedAt = now;
    }

    public String getEmail() {
        return email;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public int getAttempts() {
        return attempts;
    }
}
