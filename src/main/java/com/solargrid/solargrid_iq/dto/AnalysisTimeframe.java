package com.solargrid.solargrid_iq.dto;

import java.util.Locale;

public enum AnalysisTimeframe {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY;

    public static AnalysisTimeframe fromParameter(String value) {
        try {
            return value == null || value.isBlank()
                    ? MONTHLY
                    : valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Period must be daily, weekly, monthly, or yearly.", exception);
        }
    }

    public String parameterValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
