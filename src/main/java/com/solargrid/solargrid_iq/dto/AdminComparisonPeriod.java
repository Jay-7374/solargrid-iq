package com.solargrid.solargrid_iq.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

public enum AdminComparisonPeriod {
    ALL("all"),
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    YEARLY("yearly");

    private final String parameterValue;

    AdminComparisonPeriod(String parameterValue) {
        this.parameterValue = parameterValue;
    }

    public String parameterValue() {
        return parameterValue;
    }

    public static AdminComparisonPeriod fromParameter(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        for (AdminComparisonPeriod period : values()) {
            if (period.parameterValue.equalsIgnoreCase(value)) {
                return period;
            }
        }
        throw new IllegalArgumentException("Select a valid reporting period.");
    }

    public DateRange dateRange(LocalDate today, LocalDate from, LocalDate to) {
        LocalDate periodStart = switch (this) {
            case ALL -> null;
            case DAILY -> today;
            case WEEKLY -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTHLY -> today.withDayOfMonth(1);
            case YEARLY -> today.withDayOfYear(1);
        };
        LocalDate periodEnd = switch (this) {
            case ALL, DAILY -> this == ALL ? null : today;
            case WEEKLY -> periodStart.plusDays(6);
            case MONTHLY -> today.with(TemporalAdjusters.lastDayOfMonth());
            case YEARLY -> today.with(TemporalAdjusters.lastDayOfYear());
        };

        LocalDate effectiveFrom = from == null ? periodStart : from;
        LocalDate effectiveTo = to == null ? periodEnd : to;
        if (periodStart != null && effectiveFrom != null && effectiveFrom.isBefore(periodStart)) {
            effectiveFrom = periodStart;
        }
        if (periodEnd != null && effectiveTo != null && effectiveTo.isAfter(periodEnd)) {
            effectiveTo = periodEnd;
        }
        if (effectiveFrom != null && effectiveTo != null && effectiveFrom.isAfter(effectiveTo)) {
            throw new IllegalArgumentException("The selected date range contains no dates for this period.");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    public record DateRange(LocalDate from, LocalDate to) {
    }
}
