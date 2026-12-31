package vn.sccs.otp.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "otp_challenges")
public class OtpChallenge {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private OtpPurpose purpose;

    @Column(name = "target_ref", length = 100)
    private String targetRef;

    @Column(name = "code_hash", nullable = false)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OtpChallenge() {}

    public OtpChallenge(
            String id,
            Long accountId,
            OtpPurpose purpose,
            String targetRef,
            String codeHash,
            Instant expiresAt,
            int maxAttempts,
            Instant createdAt) {
        this.id = id;
        this.accountId = accountId;
        this.purpose = purpose;
        this.targetRef = targetRef;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.attempts = 0;
        this.maxAttempts = maxAttempts;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public Long getAccountId() { return accountId; }
    public OtpPurpose getPurpose() { return purpose; }
    public String getTargetRef() { return targetRef; }
    public String getCodeHash() { return codeHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getUsedAt() { return usedAt; }
    public Instant getInvalidatedAt() { return invalidatedAt; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isUsed() { return usedAt != null; }
    public boolean isInvalidated() { return invalidatedAt != null; }

    public void markUsed(Instant now) {
        this.usedAt = now;
    }

    public void invalidate(Instant now) {
        if (this.invalidatedAt == null) {
            this.invalidatedAt = now;
        }
    }

    public boolean recordFailedAttempt(Instant now) {
        this.attempts++;
        if (this.attempts >= this.maxAttempts) {
            this.invalidatedAt = now;
            return true;
        }
        return false;
    }
}
