package com.solargrid.solargrid_iq.dto;

public record PortfolioSiteSummary(
        Long siteId,
        String siteName,
        String state,
        double capacityKw,
        double actualEnergyKwh,
        double expectedEnergyKwh,
        double averagePerformanceRatio,
        long activeAlertCount) {

    public double soilingLossKwh() {
        return Math.max(0.0, expectedEnergyKwh - actualEnergyKwh);
    }
}
