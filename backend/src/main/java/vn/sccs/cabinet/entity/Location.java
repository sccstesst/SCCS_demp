package vn.sccs.cabinet.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "locations")
public class Location {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String code;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(nullable = false, length = 120)
    private String building;
    @Column(length = 32)
    private String floor;
    @Column(length = 64)
    private String room;

    protected Location() {}
    public Location(String code, String name, String building, String floor, String room) {
        this.code = code;
        this.name = name;
        this.building = building;
        this.floor = floor;
        this.room = room;
    }
    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getBuilding() { return building; }
    public String getFloor() { return floor; }
    public String getRoom() { return room; }
    public void update(String name, String building, String floor, String room) {
        this.name = name; this.building = building; this.floor = floor; this.room = room;
    }
}
