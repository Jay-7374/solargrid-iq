package com.solargrid.solargrid_iq.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SiteAnalysisSnapshot(
        Long siteId,
        String siteName,
        LocalDate fromDate,
        LocalDate toDate,
        double estimatedEnergyLostKwh,
        BigDecimal estimatedFinancialLossInr,
        Double soilingDegradationRatePercentPerDay,
        Double currentPerformanceRatio,
        double averageExpectedEnergyKwhPerDay,
        List<DailyEnergy> dailyEnergy) {

    public record DailyEnergy(
            LocalDate date,
            double actualEnergyKwh,
            double expectedEnergyKwh) {
    }
}
