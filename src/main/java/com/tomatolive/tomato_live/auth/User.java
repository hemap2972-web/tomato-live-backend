package com.tomatolive.tomato_live.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private double lat;
    private double lng;
    private int maxCapacity;
    private int activeOrdersCount;

    public User() {}

    public User(String id, Role role, double lat, double lng, int maxCapacity) {
        this.id = id;
        this.role = role;
        this.lat = lat;
        this.lng = lng;
        this.maxCapacity = maxCapacity;
        this.activeOrdersCount = 0;
    }

    public String getId() { return id; }
    public Role getRole() { return role; }
    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public int getMaxCapacity() { return maxCapacity; }
    public int getActiveOrdersCount() { return activeOrdersCount; }
    public void setActiveOrdersCount(int activeOrdersCount) { this.activeOrdersCount = activeOrdersCount; }
}
