package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.controller.DashboardController;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class DashboardControllerTest {

    @Test
    void dashboardLoadsReadingDataForSelectedSiteOnly() {
        SolarSite firstSite = new SolarSite("North Roof", 50.0, "North");
        firstSite.setId(1L);
        SolarSite selectedSite = new SolarSite("South Roof", 30.0, "South");
        selectedSite.setId(2L);

        DailyReading reading = new DailyReading();
        reading.setId(10L);
        reading.setSolarSite(selectedSite);
        reading.setReadingDate(LocalDate.now());
        reading.setEnergyKwh(90.0);
        reading.setIrradiance(5.0);
        reading.setPerformanceRatio(60.0);

        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        AlertLogRepository alertRepo = mock(AlertLogRepository.class);
        SolarMonitoringService monitoringService = mock(SolarMonitoringService.class);
        Model model = mock(Model.class);
        when(siteRepo.findAll()).thenReturn(List.of(firstSite, selectedSite));
        when(readingRepo.findBySolarSite_IdOrderByReadingDateAscIdAsc(2L)).thenReturn(List.of(reading));
        when(readingRepo.findBySolarSite_IdOrderByIdDesc(2L)).thenReturn(List.of(reading));
        when(readingRepo.findTop15BySolarSite_IdOrderByIdDesc(2L)).thenReturn(List.of(reading));
        when(alertRepo.findBySolarSite_IdAndResolvedFalseOrderByReadingDateDescIdDesc(2L)).thenReturn(List.of());
        when(alertRepo.findBySolarSite_IdAndResolvedTrueOrderByIdDesc(2L)).thenReturn(List.of());

        DashboardController controller = new DashboardController(
                siteRepo, readingRepo, alertRepo, monitoringService);

        controller.dashboard(model, 2L);

        verify(model).addAttribute("selectedSite", selectedSite);
        verify(model).addAttribute("readings", List.of(reading));
        verify(model).addAttribute("latestReading", reading);
        verify(model).addAttribute("resolvedAlerts", List.of());
        verify(readingRepo, never()).findAllByOrderByReadingDateAsc();
        verify(readingRepo, never()).findAllByOrderByIdDesc();
        verify(alertRepo, never()).findByResolvedTrueOrderByIdDesc();
    }

    @Test
    void telemetryEndpointReturnsCreatedAfterRecordingReading() {
        SolarSiteRepository siteRepo = mock(SolarSiteRepository.class);
        DailyReadingRepository readingRepo = mock(DailyReadingRepository.class);
        AlertLogRepository alertRepo = mock(AlertLogRepository.class);
        SolarMonitoringService monitoringService = mock(SolarMonitoringService.class);
        DashboardController controller = new DashboardController(
                siteRepo, readingRepo, alertRepo, monitoringService);
        LocalDate today = LocalDate.now();
        DailyReading savedReading = new DailyReading();
        savedReading.setReadingDate(today);
        savedReading.setReadingTimestamp(LocalDateTime.now());
        savedReading.setEnergyKwh(120.0);
        savedReading.setIrradiance(4.0);
        savedReading.setPerformanceRatio(60.0);
        when(monitoringService.recordReading(2L, today, 120.0, 4.0)).thenReturn(savedReading);

        ResponseEntity<Map<String, Object>> response = controller.receiveTelemetry(Map.of(
                "siteId", 2L,
                "energyKwh", 120.0,
                "irradiance", 4.0,
                "readingDate", today.toString(),
                "timestamp", "2026-12-10T16:30:00Z",
                "esp32Node", "ESP32-2-SIM",
                "calculatedPr", 60.0));

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("LOW PR", response.getBody().get("status"));
        assertEquals(60.0, ((Number) response.getBody().get("calculatedPr")).doubleValue(), 0.001);
        assertEquals("ESP32-2-SIM", response.getBody().get("esp32Node"));
        verify(monitoringService).recordReading(2L, today, 120.0, 4.0);
    }
}
