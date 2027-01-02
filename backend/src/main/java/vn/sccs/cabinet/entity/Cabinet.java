package vn.sccs.cabinet.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "cabinets")
public class Cabinet {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String code;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(name = "qr_token", nullable = false, unique = true, length = 64, updatable = false)
    private String qrToken;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private CabinetStatus status;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    protected Cabinet() {}
    public Cabinet(String code, String name, String qrToken, Location location) {
        this.code = code;
        this.name = name;
        this.qrToken = qrToken;
        this.location = location;
        this.status = CabinetStatus.AVAILABLE;
    }
    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getQrToken() { return qrToken; }
    public CabinetStatus getStatus() { return status; }
    public Location getLocation() { return location; }
    public void update(String name, Location location) { this.name = name; this.location = location; }
    public void setStatus(CabinetStatus status) { this.status = status; }
}
