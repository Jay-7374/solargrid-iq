package com.solargrid.solargrid_iq.dto;

import java.time.LocalDate;
import java.util.List;

public record AdminStateComparisonReport(
        String period,
        LocalDate from,
        LocalDate to,
        long totalStates,
        long totalSites,
        long readingsCount,
        double totalCapacityKw,
        double actualEnergyKwh,
        double idealCleanBaselineKwh,
        double soilingLossKwh,
        double weightedAvgPr,
        long activeAlertsCount,
        List<StateComparisonRow> states) {
}
