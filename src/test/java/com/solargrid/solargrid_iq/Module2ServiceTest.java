package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import com.solargrid.solargrid_iq.service.DashboardSnapshotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class Module2ServiceTest {

    @Autowired
    private SolarMonitoringService solarService;

    @Autowired
    private DashboardSnapshotService snapshotService;

    @Autowired
    private SolarSiteRepository siteRepo;

    @Autowired
    private AppUserRepository userRepo;

    @Autowired
    private AlertLogRepository alertRepo;

    @Test
    void testPerformanceRatioAndSoilingAlertTrigger() {
        // 1. Create a 10 kWp test site
        AppUser owner = userRepo.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite testSite = new SolarSite("Test Rooftop Array", 10.0, "Hyderabad");
        testSite.setOwner(owner);
        testSite.setState("Telangana");
        SolarSite site = siteRepo.save(testSite);

        long initialAlerts = alertRepo.count();

        // 2. Healthy reading: 42 kWh / (10 kW * 5.0 kWh/m2) = 84% PR -> No alert
        // expected
        DailyReading healthy = solarService.recordReading(site.getId(), LocalDate.now().minusDays(1), 42.0, 5.0);
        assertEquals(84.0, healthy.getPerformanceRatio(), 0.1);
        assertEquals(initialAlerts, alertRepo.count(), "Healthy PR >= 75% should NOT trigger an alert");

        // 3. Soiled readings are evaluated for alerts only when the dashboard snapshot advances.
        DailyReading soiled = solarService.recordReading(site.getId(), LocalDate.now(), 30.0, 5.0);
        assertEquals(60.0, soiled.getPerformanceRatio(), 0.1);
        assertEquals(initialAlerts, alertRepo.count(), "An unsynced reading must not produce a visible alert.");
        snapshotService.fetchData();
        assertEquals(initialAlerts + 1, alertRepo.count(), "A snapshot must alert on newly included low PR.");
    }
}