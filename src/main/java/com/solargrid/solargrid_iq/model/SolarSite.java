package com.solargrid.solargrid_iq.model;

import jakarta.persistence.*;

@Entity
public class SolarSite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser owner;

    private String siteName;
    private double capacityKw; // Installed DC capacity in kWp
    private String location;
    private String state;
    @Enumerated(EnumType.STRING)
    @Column(name = "reminder_cadence", nullable = false, length = 20, columnDefinition = "varchar(20) default 'WEEKLY'")
    private ReminderCadence reminderCadence = ReminderCadence.WEEKLY;

    public SolarSite() {
    }

    public SolarSite(String siteName, double capacityKw, String location) {
        this.siteName = siteName;
        this.capacityKw = capacityKw;
        this.location = location;
    }

    public SolarSite(String siteName, double capacityKw, String location, String state, AppUser owner) {
        this.siteName = siteName;
        this.capacityKw = capacityKw;
        this.location = location;
        this.state = state;
        this.owner = owner;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AppUser getOwner() {
        return owner;
    }

    public void setOwner(AppUser owner) {
        this.owner = owner;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public double getCapacityKw() {
        return capacityKw;
    }

    public void setCapacityKw(double capacityKw) {
        this.capacityKw = capacityKw;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public ReminderCadence getReminderCadence() {
        return reminderCadence == null ? ReminderCadence.WEEKLY : reminderCadence;
    }

    public void setReminderCadence(ReminderCadence reminderCadence) {
        this.reminderCadence = reminderCadence == null ? ReminderCadence.WEEKLY : reminderCadence;
    }

    @PrePersist
    @PreUpdate
    private void defaultReminderCadence() {
        if (reminderCadence == null) {
            reminderCadence = ReminderCadence.WEEKLY;
        }
    }
}
