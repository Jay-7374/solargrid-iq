package com.solargrid.solargrid_iq.dto;

public record PeriodAnalysis(
        String label,
        long readingCount,
        double averageIrradiance,
        double actualEnergyKwh,
        double expectedEnergyKwh,
        double averagePerformanceRatio,
        double minimumPerformanceRatio,
        double maximumPerformanceRatio,
        long lowPrDays,
        long alertCount,
        long resolvedAlertCount) {

    public double soilingLossKwh() {
        return Math.max(0.0, expectedEnergyKwh - actualEnergyKwh);
    }
}
