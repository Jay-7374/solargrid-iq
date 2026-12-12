package com.solargrid.solargrid_iq.model;

public enum ReminderCadence {
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30);

    private final String displayName;
    private final int intervalDays;

    ReminderCadence(String displayName, int intervalDays) {
        this.displayName = displayName;
        this.intervalDays = intervalDays;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getIntervalDays() {
        return intervalDays;
    }
}
