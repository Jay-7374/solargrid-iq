package com.solargrid.solargrid_iq.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

@Entity
public class DailyReading {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "site_id")
    private SolarSite solarSite;

    private LocalDate readingDate;
    @Column(nullable = true)
    private LocalTime readingTime;
    @Column(nullable = true)
    private LocalDateTime recordedAt;
    private double energyKwh; // Actual AC energy generated (kWh)
    private double irradiance; // Solar irradiation (kWh/m²)
    private double performanceRatio; // Calculated Performance Ratio (%)

    public DailyReading() {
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

    public LocalTime getReadingTime() {
        return readingTime;
    }

    public void setReadingTime(LocalTime readingTime) {
        this.readingTime = readingTime;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(LocalDateTime recordedAt) {
        this.recordedAt = recordedAt;
    }

    public double getEnergyKwh() {
        return energyKwh;
    }

    public void setEnergyKwh(double energyKwh) {
        this.energyKwh = energyKwh;
    }

    public double getIrradiance() {
        return irradiance;
    }

    public void setIrradiance(double irradiance) {
        this.irradiance = irradiance;
    }

    public double getPerformanceRatio() {
        return performanceRatio;
    }

    public void setPerformanceRatio(double performanceRatio) {
        this.performanceRatio = performanceRatio;
    }

    @PrePersist
    private void setRecordedAtIfMissing() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        }
    }
}
