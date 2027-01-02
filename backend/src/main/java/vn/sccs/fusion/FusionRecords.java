package vn.sccs.fusion;

import jakarta.persistence.*;

@Entity
@Table(name="fusion_sessions")
class FusionSession {
    @Id @Column(length=64) String id;
    @Column(name="cabinet_id", nullable=false, length=64) String cabinetId;
    @Column(nullable=false) boolean demo;
    @Column(nullable=false) boolean open;
    @Column(name="created_ms", nullable=false) long createdMs;
    @Column(name="references_json", nullable=false, length=4000) String referencesJson;
    @Column(nullable=false) double tolerance;
    @Column(name="stable_band", nullable=false) double stableBand;
    protected FusionSession() {}
}

@Entity
@Table(name="fusion_ai_events", indexes=@Index(name="idx_fusion_event_session", columnList="session_id,occurred_ms"))
class FusionAiEvent {
    @Id @Column(length=128) String id;
    @Column(name="session_id", nullable=false, length=64) String sessionId;
    @Column(name="track_id") Integer trackId;
    @Column(nullable=false, length=64) String sku;
    @Column(nullable=false, length=16) String action;
    @Column(name="occurred_ms", nullable=false) long occurredMs;
    @Column(nullable=false) double confidence;
    protected FusionAiEvent() {}
}

@Entity
@Table(name="fusion_weight_samples", uniqueConstraints=@UniqueConstraint(name="uq_fusion_weight_time", columnNames={"session_id","observed_ms"}))
class FusionWeightSample {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(name="session_id", nullable=false, length=64) String sessionId;
    @Column(name="observed_ms", nullable=false) long observedMs;
    @Column(nullable=false) double grams;
    protected FusionWeightSample() {}
}
