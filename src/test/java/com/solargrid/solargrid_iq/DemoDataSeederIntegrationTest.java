package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.config.DemoDataSeeder;
import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.ReminderCadence;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.model.SystemSyncState;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.repository.SystemSyncStateRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("demo-seed")
class DemoDataSeederIntegrationTest {
    @Autowired
    private DemoDataSeeder seeder;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private SolarSiteRepository siteRepository;

    @Autowired
    private DailyReadingRepository readingRepository;

    @Autowired
    private AlertLogRepository alertRepository;

    @Autowired
    private SystemSyncStateRepository syncStateRepository;

    @Test
    void seedsPresentationDatasetIdempotentlyIntoConfiguredLocalDatabase() {
        long siteCountBefore = siteRepository.count();
        long readingCountBefore = readingRepository.count();
        long alertCountBefore = alertRepository.count();

        seeder.seed();

        assertEquals(siteCountBefore, siteRepository.count());
        assertEquals(readingCountBefore, readingRepository.count());
        assertEquals(alertCountBefore, alertRepository.count());

        AppUser jay = userRepository.findByUsernameIgnoreCase("jay").orElseThrow();
        List<SolarSite> jaySites = siteRepository.findAllByOwner_IdOrderBySiteNameAsc(jay.getId());
        assertTrue(jaySites.stream().anyMatch(site -> site.getSiteName().equals("Jay Rooftop Solar")));
        assertTrue(jaySites.stream().anyMatch(site -> site.getSiteName().equals("Minny RS Array")));
        assertTrue(jaySites.stream().anyMatch(site -> site.getSiteName().equals("Hyderabad Tech Park East")));
        assertEquals(3, jaySites.stream()
                .filter(site -> List.of("Jay Rooftop Solar", "Minny RS Array", "Hyderabad Tech Park East")
                        .contains(site.getSiteName()))
                .count());

        SolarSite rooftop = seededSite(jay, "Jay Rooftop Solar");
        SolarSite minny = seededSite(jay, "Minny RS Array");
        SolarSite techPark = seededSite(jay, "Hyderabad Tech Park East");
        assertEquals(ReminderCadence.WEEKLY, rooftop.getReminderCadence());
        assertEquals(ReminderCadence.WEEKLY, minny.getReminderCadence());
        assertEquals(ReminderCadence.MONTHLY, techPark.getReminderCadence());
        assertLatestDayCoverage(rooftop);
        assertLatestDayCoverage(minny);
        assertLatestDayCoverage(techPark);
        assertHistoryCoverage(rooftop);
        assertHistoryCoverage(minny);
        assertHistoryCoverage(techPark);

        List<AlertLog> minnyOpen = openAlerts(minny);
        assertEquals(1, minnyOpen.size());
        assertTrue(minnyOpen.get(0).getAffectedReadingsCount() > 1);
        assertTrue(minnyOpen.get(0).getReminderCount() >= 1);
        assertTrue(minnyOpen.get(0).getLowestPr() < 75.0);
        assertTrue(openAlerts(seededSiteByName("Jodhpur Desert Array")).size() == 1);
        assertTrue(alertRepository.findBySolarSite_IdOrderByReadingDateDesc(rooftop.getId()).stream()
                .anyMatch(AlertLog::isResolved));
        assertTrue(alertRepository.findAll().stream().filter(AlertLog::isResolved).count() >= 5);

        SystemSyncState cutoff = syncStateRepository.findById(1L).orElseThrow();
        assertEquals(LocalDateTime.of(2026, 12, 12, 16, 30), cutoff.getLastSyncCutoff());
        assertTrue(readingRepository.count() >= 8L * 500L);
    }

    private SolarSite seededSite(AppUser owner, String siteName) {
        return siteRepository.findAllByOwner_IdOrderBySiteNameAsc(owner.getId()).stream()
                .filter(site -> siteName.equals(site.getSiteName()))
                .findFirst()
                .orElseThrow();
    }

    private SolarSite seededSiteByName(String siteName) {
        return siteRepository.findAll().stream()
                .filter(site -> siteName.equals(site.getSiteName()))
                .findFirst()
                .orElseThrow();
    }

    private List<AlertLog> openAlerts(SolarSite site) {
        return alertRepository.findBySolarSite_IdOrderByReadingDateDesc(site.getId()).stream()
                .filter(alert -> !alert.isResolved())
                .toList();
    }

    private void assertLatestDayCoverage(SolarSite site) {
        List<DailyReading> readings = readingRepository
                .findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(site.getId()).stream()
                .filter(reading -> LocalDate.of(2026, 12, 12).equals(reading.getReadingDate()))
                .toList();
        assertEquals(11, readings.size());
        assertEquals(LocalTime.of(6, 0), readings.get(0).getReadingTime());
        assertEquals(LocalTime.of(16, 0), readings.get(10).getReadingTime());
        for (DailyReading reading : readings) {
            double expectedEnergy = Math.round(site.getCapacityKw()
                    * reading.getIrradiance()
                    * reading.getPerformanceRatio() / 100.0 * 100.0) / 100.0;
            assertEquals(expectedEnergy, reading.getEnergyKwh(), 0.001);
            assertEquals(reading.getReadingDate().atTime(reading.getReadingTime()), reading.getRecordedAt());
        }
    }

    private void assertHistoryCoverage(SolarSite site) {
        List<DailyReading> readings = readingRepository
                .findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(site.getId());
        assertTrue(readings.stream().anyMatch(reading ->
                LocalDate.of(2025, 7, 1).equals(reading.getReadingDate())));
        assertTrue(readings.stream().anyMatch(reading ->
                LocalDate.of(2026, 12, 12).equals(reading.getReadingDate())));
        assertTrue(readings.stream().anyMatch(reading ->
                LocalDate.of(2026, 1, 1).equals(reading.getReadingDate())));
        assertTrue(readings.size() >= 520);
    }
}
