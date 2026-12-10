package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class Module2ServiceTest {

    @Autowired
    private SolarMonitoringService solarService;

    @Autowired
    private SolarSiteRepository siteRepo;

    @Autowired
    private DailyReadingRepository readingRepo;

    @Autowired
    private AlertLogRepository alertRepo;

    @Test
    void testPerformanceRatioAndSoilingAlertTrigger() {
        // 1. Create a 10 kWp test site
        SolarSite site = siteRepo.save(new SolarSite("Test Rooftop Array", 10.0, "Hyderabad"));

        long initialAlerts = alertRepo.count();

        // 2. Healthy reading: 42 kWh / (10 kW * 5.0 kWh/m2) = 84% PR -> No alert
        // expected
        LocalDateTime captureStarted = LocalDateTime.now().minusSeconds(1);
        LocalDate readingDate = LocalDate.now().minusDays(1);
        DailyReading healthy = solarService.recordReading(site.getId(), readingDate, 42.0, 5.0);
        assertEquals(84.0, healthy.getPerformanceRatio(), 0.1);
        assertNotNull(healthy.getReadingTimestamp());
        assertEquals(readingDate, healthy.getReadingDate());
        assertFalse(healthy.getReadingTimestamp().isBefore(captureStarted));
        assertFalse(healthy.getReadingTimestamp().isAfter(LocalDateTime.now().plusSeconds(1)));
        assertEquals(initialAlerts, alertRepo.count(), "Healthy PR >= 75% should NOT trigger an alert");

        // 3. Soiled reading: 30 kWh / (10 kW * 5.0 kWh/m2) = 60% PR -> Alert MUST
        // trigger
        DailyReading soiled = solarService.recordReading(site.getId(), LocalDate.now(), 30.0, 5.0);
        assertEquals(60.0, soiled.getPerformanceRatio(), 0.1);
        assertEquals(initialAlerts + 1, alertRepo.count(), "Soiled PR < 75% MUST create an AlertLog row");
    }
}