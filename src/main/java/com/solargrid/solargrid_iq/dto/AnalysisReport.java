package com.solargrid.solargrid_iq.dto;

import java.util.List;

public record AnalysisReport(
        List<PeriodAnalysis> periods,
        double actualEnergyKwh,
        double expectedEnergyKwh,
        double averagePerformanceRatio,
        long lowPrEvents,
        long alertCount,
        long resolvedCleaningCount,
        String bestPeriod,
        String worstPeriod) {

    public double soilingLossKwh() {
        return Math.max(0.0, expectedEnergyKwh - actualEnergyKwh);
    }

    public static AnalysisReport empty() {
        return new AnalysisReport(List.of(), 0.0, 0.0, 0.0, 0, 0, 0, "—", "—");
    }
}
