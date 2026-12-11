package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.model.*;
import com.solargrid.solargrid_iq.repository.*;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import java.time.LocalDate;

@Service
public class SolarMonitoringService {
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

    public void resolveAlert(Long alertId) {
        alertRepo.findById(alertId).ifPresent(alert -> {
            alert.setResolved(true);
            alertRepo.save(alert);
        });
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
