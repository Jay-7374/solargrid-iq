package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.dto.SiteAnalysisSnapshot;
import com.solargrid.solargrid_iq.dto.SiteFleetSummary;
import com.solargrid.solargrid_iq.model.*;
import com.solargrid.solargrid_iq.repository.*;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class SolarMonitoringService {
    private static final BigDecimal ENERGY_RATE_INR_PER_KWH = new BigDecimal("7.50");
    private static final double PR_TARGET = 75.0;

    private final SolarSiteRepository siteRepo;
    private final DailyReadingRepository readingRepo;
    private final AlertLogRepository alertRepo;

    public SolarMonitoringService(SolarSiteRepository siteRepo,
            DailyReadingRepository readingRepo,
            AlertLogRepository alertRepo) {
        this.siteRepo = siteRepo;
        this.readingRepo = readingRepo;
        this.alertRepo = alertRepo;
    }

    public DailyReading recordReading(Long siteId, LocalDate date, double energyKwh, double irradiance) {
        SolarSite site = siteRepo.findById(siteId).orElseThrow();

        double expectedKwh = site.getCapacityKw() * irradiance;
        double pr = expectedKwh > 0 ? Math.round((energyKwh / expectedKwh) * 1000.0) / 10.0 : 0.0;

        DailyReading reading = new DailyReading();
        reading.setSolarSite(site);
        reading.setReadingDate(date);
        reading.setReadingTimestamp(LocalDateTime.now());
        reading.setEnergyKwh(energyKwh);
        reading.setIrradiance(irradiance);
        reading.setPerformanceRatio(pr);
        DailyReading saved = readingRepo.save(reading);

        if (pr < 75.0) {
            String msg = String.format("PR dropped to %.1f%% on %s — Inspect panels for dust, soiling, or shading.",
                    pr, site.getSiteName());
            alertRepo.save(new AlertLog(site, date, msg));
        }
        return saved;
    }

    public SolarSite addSite(String siteName, double capacityKw, String location) {
        return siteRepo.save(new SolarSite(siteName, capacityKw, location));
    }

    public List<SiteFleetSummary> getFleetOverview() {
        return siteRepo.findAll().stream().map(site -> readingRepo
                .findTopBySolarSite_IdOrderByIdDesc(site.getId())
                .map(reading -> new SiteFleetSummary(
                        site.getId(),
                        site.getSiteName(),
                        site.getCapacityKw(),
                        reading.getIrradiance(),
                        reading.getPerformanceRatio(),
                        reading.getPerformanceRatio() < PR_TARGET ? "LOW PR" : "OPTIMAL"))
                .orElseGet(() -> new SiteFleetSummary(
                        site.getId(),
                        site.getSiteName(),
                        site.getCapacityKw(),
                        null,
                        null,
                        "NO DATA")))
                .toList();
    }

    public Optional<AlertLog> resolveAlert(Long alertId) {
        return alertRepo.findById(alertId).map(alert -> {
            if (alert.isResolved() && alert.getResolvedAt() != null) {
                return alert;
            }
            alert.setResolved(true);
            alert.setResolvedAt(LocalDateTime.now());
            return alertRepo.save(alert);
        });
    }

    public Optional<SiteAnalysisSnapshot> analyzeSite(Long siteId) {
        return siteRepo.findById(siteId).map(site -> {
            LocalDate toDate = LocalDate.now();
            LocalDate fromDate = toDate.minusDays(6);
            List<DailyReading> readings = readingRepo
                    .findBySolarSite_IdAndReadingDateBetweenOrderByReadingDateAscIdAsc(siteId, fromDate, toDate);
            Map<LocalDate, DailySummary> dailySummaries = new LinkedHashMap<>();

            for (int day = 0; day < 7; day++) {
                dailySummaries.put(fromDate.plusDays(day), new DailySummary());
            }

            double energyLostKwh = 0.0;
            for (DailyReading reading : readings) {
                double expectedEnergyKwh = site.getCapacityKw() * reading.getIrradiance();
                DailySummary dailySummary = dailySummaries.get(reading.getReadingDate());
                dailySummary.actualEnergyKwh += reading.getEnergyKwh();
                dailySummary.expectedEnergyKwh += expectedEnergyKwh;
                dailySummary.performanceRatioTotal += reading.getPerformanceRatio();
                dailySummary.readingCount++;

                if (reading.getPerformanceRatio() < PR_TARGET) {
                    energyLostKwh += Math.max(
                            0.0,
                            expectedEnergyKwh * PR_TARGET / 100.0 - reading.getEnergyKwh());
                }
            }

            List<SiteAnalysisSnapshot.DailyEnergy> dailyEnergy = new ArrayList<>();
            dailySummaries.forEach((date, summary) -> dailyEnergy.add(new SiteAnalysisSnapshot.DailyEnergy(
                    date,
                    roundToOneDecimal(summary.actualEnergyKwh),
                    roundToOneDecimal(summary.expectedEnergyKwh))));
            List<DailySummary> activeDays = dailySummaries.values().stream()
                    .filter(summary -> summary.readingCount > 0)
                    .toList();
            double averageExpectedEnergyKwhPerDay = activeDays.isEmpty()
                    ? 0.0
                    : activeDays.stream().mapToDouble(summary -> summary.expectedEnergyKwh).average().orElse(0.0);
            Double currentPerformanceRatio = readingRepo.findTopBySolarSite_IdOrderByIdDesc(siteId)
                    .map(DailyReading::getPerformanceRatio)
                    .orElse(null);

            double roundedEnergyLostKwh = BigDecimal.valueOf(energyLostKwh)
                    .setScale(2, RoundingMode.HALF_UP)
                    .doubleValue();
            BigDecimal financialLossInr = BigDecimal.valueOf(roundedEnergyLostKwh)
                    .multiply(ENERGY_RATE_INR_PER_KWH)
                    .setScale(2, RoundingMode.HALF_UP);

            return new SiteAnalysisSnapshot(
                    site.getId(),
                    site.getSiteName(),
                    fromDate,
                    toDate,
                    roundedEnergyLostKwh,
                    financialLossInr,
                    calculateDegradationRate(fromDate, dailySummaries),
                    currentPerformanceRatio,
                    averageExpectedEnergyKwhPerDay,
                    dailyEnergy);
        });
    }

    private Double calculateDegradationRate(LocalDate fromDate, Map<LocalDate, DailySummary> dailySummaries) {
        List<Map.Entry<LocalDate, DailySummary>> samples = dailySummaries.entrySet().stream()
                .filter(entry -> entry.getValue().readingCount > 0)
                .toList();
        if (samples.size() < 2) {
            return null;
        }

        double meanDay = samples.stream()
                .mapToDouble(entry -> ChronoUnit.DAYS.between(fromDate, entry.getKey()))
                .average()
                .orElseThrow();
        double meanPr = samples.stream()
                .mapToDouble(entry -> entry.getValue().performanceRatioTotal / entry.getValue().readingCount)
                .average()
                .orElseThrow();

        double covariance = 0.0;
        double dayVariance = 0.0;
        for (Map.Entry<LocalDate, DailySummary> sample : samples) {
            double dayOffset = ChronoUnit.DAYS.between(fromDate, sample.getKey());
            double averagePr = sample.getValue().performanceRatioTotal / sample.getValue().readingCount;
            covariance += (dayOffset - meanDay) * (averagePr - meanPr);
            dayVariance += Math.pow(dayOffset - meanDay, 2);
        }

        double dailyPrSlope = covariance / dayVariance;
        return Math.round(Math.max(0.0, -dailyPrSlope) * 100.0) / 100.0;
    }

    private double roundToOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static class DailySummary {
        private double actualEnergyKwh;
        private double expectedEnergyKwh;
        private double performanceRatioTotal;
        private int readingCount;
    }

    @PostConstruct
    public void seedSampleData() {
        if (siteRepo.count() == 0) {
            SolarSite site = siteRepo.save(new SolarSite("Main Academic Block Rooftop", 50.0, "Hyderabad Campus"));
            recordReading(site.getId(), LocalDate.now().minusDays(5), 205.0, 5.0); // 82.0%
            recordReading(site.getId(), LocalDate.now().minusDays(4), 198.0, 4.9); // 80.8%
            recordReading(site.getId(), LocalDate.now().minusDays(3), 196.8, 4.8); // 82.0%
            recordReading(site.getId(), LocalDate.now().minusDays(2), 188.0, 5.2); // 72.3% -> Alert
            recordReading(site.getId(), LocalDate.now().minusDays(1), 178.5, 5.0); // 71.4% -> Alert
        }
    }
}
