package com.solargrid.solargrid_iq.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class AlertLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "site_id")
    private SolarSite solarSite;

    private LocalDate readingDate;
    private String message;
    private boolean resolved = false;

    public AlertLog() {
    }

    public AlertLog(SolarSite solarSite, LocalDate readingDate, String message) {
        this.solarSite = solarSite;
        this.readingDate = readingDate;
        this.message = message;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public SolarSite getSolarSite() {
        return solarSite;
    }

    public void setSolarSite(SolarSite solarSite) {
        this.solarSite = solarSite;
    }

    public LocalDate getReadingDate() {
        return readingDate;
    }

    public void setReadingDate(LocalDate readingDate) {
        this.readingDate = readingDate;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void setResolved(boolean resolved) {
        this.resolved = resolved;
    }
}
