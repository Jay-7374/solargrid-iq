package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.dto.SiteAnalysisSnapshot;
import com.solargrid.solargrid_iq.dto.SiteFleetSummary;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class SolarAnalyticsServiceTest {

    @Test
    void recordsCaptureTimestampAtIngestionTime() {
        SolarSite site = new SolarSite("Test Rooftop", 10.0, "Test");
        site.setId(5L);
        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        when(siteRepo.findById(5L)).thenReturn(Optional.of(site));
        when(readingRepo.save(any(DailyReading.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SolarMonitoringService service = new SolarMonitoringService(
                siteRepo,
                readingRepo,
                mock(AlertLogRepository.class));
        LocalDate readingDate = LocalDate.now().minusDays(1);
        LocalDateTime beforeRecording = LocalDateTime.now().minusSeconds(1);

        DailyReading saved = service.recordReading(5L, readingDate, 42.0, 5.0);
        LocalDateTime afterRecording = LocalDateTime.now().plusSeconds(1);

        assertEquals(readingDate, saved.getReadingDate());
        assertFalse(saved.getReadingTimestamp().isBefore(beforeRecording));
        assertFalse(saved.getReadingTimestamp().isAfter(afterRecording));
    }

    @Test
    void fleetOverviewSummarizesLatestReadingForEachSite() {
        SolarSite optimalSite = new SolarSite("North Roof", 50.0, "North");
        optimalSite.setId(1L);
        SolarSite lowSite = new SolarSite("South Roof", 30.0, "South");
        lowSite.setId(2L);
        SolarSite emptySite = new SolarSite("Carport", 20.0, "East");
        emptySite.setId(3L);

        DailyReading optimalReading = reading(optimalSite, LocalDate.now(), 225.0, 5.0, 90.0);
        DailyReading lowReading = reading(lowSite, LocalDate.now(), 90.0, 5.0, 60.0);

        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        when(siteRepo.findAll()).thenReturn(List.of(optimalSite, lowSite, emptySite));
        when(readingRepo.findTopBySolarSite_IdOrderByIdDesc(1L)).thenReturn(Optional.of(optimalReading));
        when(readingRepo.findTopBySolarSite_IdOrderByIdDesc(2L)).thenReturn(Optional.of(lowReading));
        when(readingRepo.findTopBySolarSite_IdOrderByIdDesc(3L)).thenReturn(Optional.empty());

        SolarMonitoringService service = new SolarMonitoringService(
                siteRepo,
                readingRepo,
                mock(AlertLogRepository.class));

        List<SiteFleetSummary> fleet = service.getFleetOverview();

        assertEquals(3, fleet.size());
        assertEquals("OPTIMAL", fleet.get(0).status());
        assertEquals(5.0, fleet.get(0).latestIrradiance(), 0.01);
        assertEquals("LOW PR", fleet.get(1).status());
        assertEquals("NO DATA", fleet.get(2).status());
        assertEquals(20.0, fleet.get(2).capacityKw(), 0.01);
    }

    @Test
    void calculatesSevenDayEnergyLossFinancialLossAndDegradationRate() {
        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);
        SolarSite site = new SolarSite("Test Rooftop", 50.0, "Test");
        site.setId(7L);

        DailyReading yesterdayReading = reading(site, yesterday, 40.0, 1.0, 80.0);
        DailyReading todayReading = reading(site, today, 35.0, 1.0, 70.0);

        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        when(siteRepo.findById(7L)).thenReturn(Optional.of(site));
        when(readingRepo.findBySolarSite_IdAndReadingDateBetweenOrderByReadingDateAscIdAsc(
                7L, today.minusDays(6), today)).thenReturn(List.of(yesterdayReading, todayReading));
        when(readingRepo.findTopBySolarSite_IdOrderByIdDesc(7L)).thenReturn(Optional.of(todayReading));

        SolarMonitoringService service = new SolarMonitoringService(
                siteRepo,
                readingRepo,
                mock(AlertLogRepository.class));

        SiteAnalysisSnapshot analysis = service.analyzeSite(7L).orElseThrow();

        assertEquals(2.5, analysis.estimatedEnergyLostKwh(), 0.01);
        assertEquals(new BigDecimal("18.75"), analysis.estimatedFinancialLossInr());
        assertEquals(10.0, analysis.soilingDegradationRatePercentPerDay(), 0.01);
        assertEquals(7, analysis.dailyEnergy().size());
        assertEquals(today.minusDays(6), analysis.dailyEnergy().get(0).date());
        assertEquals(40.0, analysis.dailyEnergy().get(5).actualEnergyKwh(), 0.01);
        assertEquals(50.0, analysis.dailyEnergy().get(5).expectedEnergyKwh(), 0.01);
        assertEquals(70.0, analysis.currentPerformanceRatio(), 0.01);
        assertEquals(50.0, analysis.averageExpectedEnergyKwhPerDay(), 0.01);
    }

    @Test
    void preservesTwoDecimalPrecisionForEnergyLossAndValue() {
        LocalDate today = LocalDate.now();
        SolarSite site = new SolarSite("Test Rooftop", 10.0, "Test");
        site.setId(8L);
        DailyReading lowReading = reading(site, today, 34.375, 5.0, 68.75);

        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        when(siteRepo.findById(8L)).thenReturn(Optional.of(site));
        when(readingRepo.findBySolarSite_IdAndReadingDateBetweenOrderByReadingDateAscIdAsc(
                8L, today.minusDays(6), today)).thenReturn(List.of(lowReading));

        SolarMonitoringService service = new SolarMonitoringService(
                siteRepo,
                readingRepo,
                mock(AlertLogRepository.class));

        SiteAnalysisSnapshot analysis = service.analyzeSite(8L).orElseThrow();

        assertEquals(3.13, analysis.estimatedEnergyLostKwh(), 0.001);
        assertEquals(new BigDecimal("23.48"), analysis.estimatedFinancialLossInr());
    }

    private DailyReading reading(
            SolarSite site, LocalDate date, double energyKwh, double irradiance, double performanceRatio) {
        DailyReading reading = new DailyReading();
        reading.setSolarSite(site);
        reading.setReadingDate(date);
        reading.setEnergyKwh(energyKwh);
        reading.setIrradiance(irradiance);
        reading.setPerformanceRatio(performanceRatio);
        return reading;
    }
}
