package com.solargrid.solargrid_iq.dto;

import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.DailyReading;

import java.time.LocalDate;
import java.util.List;

public record PortfolioDashboard(
        List<DailyReading> readings,
        List<AlertLog> activeAlerts,
        LocalDate latestReadingDate,
        double latestDayEnergyKwh,
        double latestDayPerformanceRatio,
        List<String> chartDates,
        List<Double> chartPerformanceRatios) {

    public static PortfolioDashboard empty() {
        return new PortfolioDashboard(List.of(), List.of(), null, 0.0, 0.0, List.of(), List.of());
    }
}
