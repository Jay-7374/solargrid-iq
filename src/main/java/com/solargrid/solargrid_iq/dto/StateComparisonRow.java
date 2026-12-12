package com.solargrid.solargrid_iq.dto;

public record StateComparisonRow(
        String state,
        long ownersCount,
        long sitesCount,
        double totalCapacityKw,
        double actualEnergyKwh,
        double idealCleanBaselineKwh,
        double soilingLossKwh,
        double weightedAvgPr,
        long activeAlertsCount) {
}
