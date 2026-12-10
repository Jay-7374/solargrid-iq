package com.solargrid.solargrid_iq.model;

import jakarta.persistence.*;

@Entity
public class SolarSite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String siteName;
    private double capacityKw; // Installed DC capacity in kWp
    private String location;

    public SolarSite() {
    }

    public SolarSite(String siteName, double capacityKw, String location) {
        this.siteName = siteName;
        this.capacityKw = capacityKw;
        this.location = location;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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
}
