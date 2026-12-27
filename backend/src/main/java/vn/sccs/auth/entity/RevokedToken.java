package vn.sccs.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "revoked_tokens")
public class RevokedToken {
    @Id @Column(length = 64)
    private String id;
    @Column(nullable = false)
    private Instant expiresAt;
    protected RevokedToken() {}
    public RevokedToken(String id, Instant expiresAt) { this.id = id; this.expiresAt = expiresAt; }
}
