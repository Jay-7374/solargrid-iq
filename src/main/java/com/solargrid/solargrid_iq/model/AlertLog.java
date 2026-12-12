package com.solargrid.solargrid_iq.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
public class AlertLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "site_id")
    private SolarSite solarSite;

    private LocalDate readingDate;
    @Column(nullable = true)
    private LocalDateTime recordedAt;
    private String message;
    private boolean resolved = false;
    @Column(name = "latest_pr")
    private Double latestPr;
    @Column(name = "lowest_pr")
    private Double lowestPr;
    @Column(name = "affected_readings_count")
    private Integer affectedReadingsCount = 1;
    @Column(name = "last_reminder_at")
    private LocalDateTime lastReminderAt;
    @Column(name = "reminder_count")
    private Integer reminderCount = 1;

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

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(LocalDateTime recordedAt) {
        this.recordedAt = recordedAt;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Double getLatestPr() {
        return latestPr;
    }

    public void setLatestPr(Double latestPr) {
        this.latestPr = latestPr;
    }

    public Double getLowestPr() {
        return lowestPr;
    }

    public void setLowestPr(Double lowestPr) {
        this.lowestPr = lowestPr;
    }

    public Integer getAffectedReadingsCount() {
        return affectedReadingsCount == null ? 1 : affectedReadingsCount;
    }

    public void setAffectedReadingsCount(Integer affectedReadingsCount) {
        this.affectedReadingsCount = affectedReadingsCount == null ? 1 : affectedReadingsCount;
    }

    public LocalDateTime getLastReminderAt() {
        return lastReminderAt;
    }

    public void setLastReminderAt(LocalDateTime lastReminderAt) {
        this.lastReminderAt = lastReminderAt;
    }

    public Integer getReminderCount() {
        return reminderCount == null ? 1 : reminderCount;
    }

    public void setReminderCount(Integer reminderCount) {
        this.reminderCount = reminderCount == null ? 1 : reminderCount;
    }

    public LocalDateTime getNextReminderAt() {
        LocalDateTime anchor = lastReminderAt;
        if (anchor == null) {
            anchor = recordedAt;
        }
        if (anchor == null && readingDate != null) {
            anchor = readingDate.atStartOfDay();
        }
        return anchor == null
                ? null
                : anchor.plusDays(solarSite == null ? ReminderCadence.WEEKLY.getIntervalDays()
                        : solarSite.getReminderCadence().getIntervalDays());
    }

    public boolean isResolved() {
        return resolved;
    }

    public void setResolved(boolean resolved) {
        this.resolved = resolved;
    }

    @PrePersist
    private void setRecordedAtIfMissing() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        }
        if (affectedReadingsCount == null) {
            affectedReadingsCount = 1;
        }
        if (reminderCount == null) {
            reminderCount = 1;
        }
    }
}
