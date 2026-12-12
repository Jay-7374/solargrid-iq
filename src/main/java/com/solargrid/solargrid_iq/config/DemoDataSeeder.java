package com.solargrid.solargrid_iq.config;

import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.ReminderCadence;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.model.SystemSyncState;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.repository.SystemSyncStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
@Profile("demo-seed")
@Order(Ordered.LOWEST_PRECEDENCE)
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final LocalDate HISTORY_START = LocalDate.of(2025, 7, 1);
    private static final LocalDate LATEST_DATE = LocalDate.of(2026, 12, 12);
    private static final LocalDateTime SNAPSHOT_CUTOFF = LocalDateTime.of(2026, 12, 12, 16, 30);
    private static final LocalTime DAILY_READING_TIME = LocalTime.NOON;
    private static final LocalTime[] INTRADAY_TIMES = {
            LocalTime.of(6, 0), LocalTime.of(7, 0), LocalTime.of(8, 0),
            LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0),
            LocalTime.NOON, LocalTime.of(13, 0), LocalTime.of(14, 0),
            LocalTime.of(15, 0), LocalTime.of(16, 0)
    };
    private static final double[] INTRADAY_IRRADIANCE = {
            0.10, 0.25, 0.45, 0.70, 0.85, 0.95, 0.95, 0.85, 0.70, 0.45, 0.25
    };
    private static final List<SiteDefinition> SITE_DEFINITIONS = List.of(
            new SiteDefinition("jay", "Jay Rooftop Solar", "Telangana", 15.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.CLEAN_RECOVERY, 1),
            new SiteDefinition("jay", "Minny RS Array", "Telangana", 20.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.GRADUAL_SOILING, 2),
            new SiteDefinition("jay", "Hyderabad Tech Park East", "Telangana", 35.0,
                    ReminderCadence.MONTHLY, PerformanceProfile.COMMERCIAL, 3),
            new SiteDefinition("demo_user", "Surat Solar Works", "Gujarat", 48.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.HIGH_PERFORMANCE, 4),
            new SiteDefinition("demo_maharashtra", "Pune Logistics Rooftop", "Maharashtra", 32.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.MODERATE, 5),
            new SiteDefinition("demo_karnataka", "Bengaluru Research Campus", "Karnataka", 42.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.HIGH_PERFORMANCE, 6),
            new SiteDefinition("demo_tamilnadu", "Coimbatore Textile Solar", "Tamil Nadu", 28.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.MODERATE, 7),
            new SiteDefinition("demo_rajasthan", "Jodhpur Desert Array", "Rajasthan", 60.0,
                    ReminderCadence.WEEKLY, PerformanceProfile.HEAVY_SOILING, 8)
    );

    private final AppUserRepository userRepository;
    private final SolarSiteRepository siteRepository;
    private final DailyReadingRepository readingRepository;
    private final AlertLogRepository alertRepository;
    private final SystemSyncStateRepository syncStateRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            AppUserRepository userRepository,
            SolarSiteRepository siteRepository,
            DailyReadingRepository readingRepository,
            AlertLogRepository alertRepository,
            SystemSyncStateRepository syncStateRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.siteRepository = siteRepository;
        this.readingRepository = readingRepository;
        this.alertRepository = alertRepository;
        this.syncStateRepository = syncStateRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        seed();
    }

    @Transactional
    public void seed() {
        Map<String, AppUser> owners = ensureOwners();
        Map<String, SolarSite> sites = ensureSites(owners);
        for (SiteDefinition definition : SITE_DEFINITIONS) {
            seedReadings(sites.get(definition.siteName()), definition);
        }
        seedHistoricalCleanings(sites);
        seedOpenIncidents(sites);
        syncStateRepository.findById(1L)
                .map(state -> {
                    state.setLastSyncCutoff(SNAPSHOT_CUTOFF);
                    return syncStateRepository.save(state);
                })
                .orElseGet(() -> syncStateRepository.save(new SystemSyncState(SNAPSHOT_CUTOFF)));

        LOGGER.info(
                "Local demo dataset ready: {} sites, {} readings, {} alerts; snapshot cutoff {}",
                siteRepository.count(),
                readingRepository.count(),
                alertRepository.count(),
                SNAPSHOT_CUTOFF);
    }

    private Map<String, AppUser> ensureOwners() {
        Map<String, AppUser> owners = new HashMap<>();
        for (SiteDefinition definition : SITE_DEFINITIONS) {
            owners.computeIfAbsent(definition.ownerUsername(), this::ensureOwner);
        }
        return owners;
    }

    private AppUser ensureOwner(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .map(existing -> {
                    if (existing.getRole() != UserRole.USER) {
                        throw new IllegalStateException(
                                "Demo owner '" + username + "' exists with a non-user role.");
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    String randomPassword = UUID.randomUUID().toString();
                    return userRepository.save(new AppUser(
                            username,
                            passwordEncoder.encode(randomPassword),
                            UserRole.USER));
                });
    }

    private Map<String, SolarSite> ensureSites(Map<String, AppUser> owners) {
        Map<String, SolarSite> sites = new HashMap<>();
        for (SiteDefinition definition : SITE_DEFINITIONS) {
            SolarSite site = siteRepository.findAllByOwner_IdOrderBySiteNameAsc(
                            owners.get(definition.ownerUsername()).getId())
                    .stream()
                    .filter(existing -> definition.siteName().equals(existing.getSiteName()))
                    .findFirst()
                    .orElseGet(SolarSite::new);
            site.setSiteName(definition.siteName());
            site.setOwner(owners.get(definition.ownerUsername()));
            site.setState(definition.state());
            site.setCapacityKw(definition.capacityKw());
            site.setLocation(locationFor(definition));
            site.setReminderCadence(definition.reminderCadence());
            sites.put(definition.siteName(), siteRepository.save(site));
        }
        return sites;
    }

    private void seedReadings(SolarSite site, SiteDefinition definition) {
        Map<ReadingKey, DailyReading> existing = new HashMap<>();
        readingRepository.findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(site.getId())
                .forEach(reading -> existing.put(new ReadingKey(reading.getReadingDate(), reading.getReadingTime()), reading));

        for (LocalDate date = HISTORY_START; date.isBefore(LATEST_DATE); date = date.plusDays(1)) {
            double irradiance = seasonalIrradiance(date, definition.noiseSeed());
            double pr = performanceRatio(date, definition);
            upsertReading(site, date, DAILY_READING_TIME, irradiance, pr, existing);
        }

        for (int index = 0; index < INTRADAY_TIMES.length; index++) {
            double irradiance = INTRADAY_IRRADIANCE[index];
            double pr = intradayPerformanceRatio(LATEST_DATE, definition, index);
            upsertReading(site, LATEST_DATE, INTRADAY_TIMES[index], irradiance, pr, existing);
        }
    }

    private void upsertReading(
            SolarSite site,
            LocalDate date,
            LocalTime time,
            double irradiance,
            double pr,
            Map<ReadingKey, DailyReading> existing) {
        ReadingKey key = new ReadingKey(date, time);
        DailyReading reading = existing.getOrDefault(key, new DailyReading());
        reading.setSolarSite(site);
        reading.setReadingDate(date);
        reading.setReadingTime(time);
        reading.setRecordedAt(date.atTime(time));
        reading.setIrradiance(round(irradiance, 2));
        reading.setPerformanceRatio(round(pr, 1));
        reading.setEnergyKwh(round(
                site.getCapacityKw() * reading.getIrradiance() * reading.getPerformanceRatio() / 100.0,
                2));
        existing.put(key, readingRepository.save(reading));
    }

    private double seasonalIrradiance(LocalDate date, int seed) {
        double seasonal = 5.5 + 1.05 * Math.cos(2.0 * Math.PI * (date.getDayOfYear() - 172.0) / 365.0);
        double dailyVariation = 0.22 * Math.sin(date.toEpochDay() * 0.73 + seed);
        return clamp(seasonal + dailyVariation, 4.2, 6.8);
    }

    private double performanceRatio(LocalDate date, SiteDefinition definition) {
        double variation = 1.1 * Math.sin(date.toEpochDay() * 0.19 + definition.noiseSeed());
        return switch (definition.profile()) {
            case CLEAN_RECOVERY -> {
                LocalDate cleaning = LocalDate.of(2026, 11, 20);
                if (date.isBefore(cleaning)) {
                    yield 85.0 + variation;
                }
                double progress = (double) ChronoUnit.DAYS.between(cleaning, date)
                        / ChronoUnit.DAYS.between(cleaning, LATEST_DATE);
                yield 79.0 + 8.0 * clamp(progress, 0.0, 1.0) + variation * 0.35;
            }
            case GRADUAL_SOILING -> {
                LocalDate declineStart = LocalDate.of(2026, 1, 1);
                if (date.isBefore(declineStart)) {
                    yield 84.5 + variation * 0.8;
                }
                double progress = (double) ChronoUnit.DAYS.between(declineStart, date)
                        / ChronoUnit.DAYS.between(declineStart, LATEST_DATE);
                yield 86.0 - 17.0 * clamp(progress, 0.0, 1.0) + variation * 0.65;
            }
            case COMMERCIAL -> 86.5 + variation * 0.9;
            case HIGH_PERFORMANCE -> 85.0 + variation * 1.3;
            case MODERATE -> 76.5 + variation * 1.25;
            case HEAVY_SOILING -> 67.0 + variation * 1.0;
        };
    }

    private double intradayPerformanceRatio(LocalDate date, SiteDefinition definition, int index) {
        double smoothCurve = 0.7 * Math.sin((index / 10.0) * Math.PI);
        return clamp(performanceRatio(date, definition) + smoothCurve, 60.0, 95.0);
    }

    private void seedHistoricalCleanings(Map<String, SolarSite> sites) {
        ensureResolvedCleaning(sites.get("Jay Rooftop Solar"), LocalDate.of(2025, 11, 18), 73.5, 1);
        ensureResolvedCleaning(sites.get("Jay Rooftop Solar"), LocalDate.of(2026, 11, 20), 78.4, 8);
        ensureResolvedCleaning(sites.get("Minny RS Array"), LocalDate.of(2025, 10, 5), 71.8, 3);
        ensureResolvedCleaning(sites.get("Hyderabad Tech Park East"), LocalDate.of(2026, 4, 12), 72.9, 2);
        ensureResolvedCleaning(sites.get("Surat Solar Works"), LocalDate.of(2026, 2, 8), 73.8, 2);
        ensureResolvedCleaning(sites.get("Pune Logistics Rooftop"), LocalDate.of(2026, 3, 14), 69.5, 4);
        ensureResolvedCleaning(sites.get("Bengaluru Research Campus"), LocalDate.of(2026, 1, 22), 74.2, 1);
        ensureResolvedCleaning(sites.get("Coimbatore Textile Solar"), LocalDate.of(2026, 5, 4), 71.7, 4);
        ensureResolvedCleaning(sites.get("Jodhpur Desert Array"), LocalDate.of(2026, 6, 2), 61.5, 18);
    }

    private void ensureResolvedCleaning(SolarSite site, LocalDate date, double pr, int lowReadings) {
        String marker = "[DEMO_SEED_CLEANING:" + date + "]";
        List<AlertLog> siteAlerts = alertRepository.findBySolarSite_IdOrderByReadingDateDesc(site.getId());
        AlertLog alert = siteAlerts.stream()
                .filter(AlertLog::isResolved)
                .filter(existing -> existing.getMessage() != null && existing.getMessage().contains(marker))
                .findFirst()
                .orElseGet(() -> new AlertLog(site, date, marker + " Scheduled panel cleaning completed."));
        alert.setSolarSite(site);
        alert.setReadingDate(date);
        alert.setRecordedAt(date.atTime(16, 30));
        alert.setLatestPr(Math.min(75.0, pr + 12.0));
        alert.setLowestPr(pr);
        alert.setAffectedReadingsCount(lowReadings);
        alert.setLastReminderAt(date.atTime(16, 30));
        alert.setReminderCount(1);
        alert.setResolved(true);
        alert.setMessage(marker + " Scheduled panel cleaning completed.");
        alertRepository.save(alert);
    }

    private void seedOpenIncidents(Map<String, SolarSite> sites) {
        upsertOpenIncident(sites.get("Minny RS Array"), LocalDate.of(2026, 8, 25), 5);
        upsertOpenIncident(sites.get("Jodhpur Desert Array"), LocalDate.of(2026, 11, 1), 3);

        for (String siteName : List.of(
                "Jay Rooftop Solar", "Hyderabad Tech Park East", "Surat Solar Works",
                "Pune Logistics Rooftop", "Bengaluru Research Campus", "Coimbatore Textile Solar")) {
            resolveUnexpectedOpenAlerts(sites.get(siteName));
        }
    }

    private void upsertOpenIncident(SolarSite site, LocalDate incidentStart, int remindersSent) {
        List<DailyReading> readings = readingRepository
                .findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(site.getId());
        List<DailyReading> lowReadings = readings.stream()
                .filter(reading -> reading.getPerformanceRatio() < 75.0)
                .toList();
        DailyReading firstLowReading = lowReadings.stream()
                .filter(reading -> !reading.getReadingDate().isBefore(incidentStart))
                .findFirst()
                .orElseGet(() -> lowReadings.get(0));
        DailyReading latestLowReading = lowReadings.get(lowReadings.size() - 1);
        Double lowestPr = lowReadings.stream().mapToDouble(DailyReading::getPerformanceRatio).min().orElseThrow();

        List<AlertLog> active = alertRepository.findBySolarSite_IdOrderByReadingDateDesc(site.getId()).stream()
                .filter(alert -> !alert.isResolved())
                .sorted(Comparator.comparing(AlertLog::getReadingDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        AlertLog incident = active.isEmpty()
                ? new AlertLog(site, firstLowReading.getReadingDate(), null)
                : active.get(0);
        for (int index = 1; index < active.size(); index++) {
            active.get(index).setResolved(true);
            alertRepository.save(active.get(index));
        }

        incident.setSolarSite(site);
        incident.setReadingDate(firstLowReading.getReadingDate());
        incident.setRecordedAt(firstLowReading.getRecordedAt());
        incident.setLatestPr(latestLowReading.getPerformanceRatio());
        incident.setLowestPr(lowestPr);
        incident.setAffectedReadingsCount((int) lowReadings.stream()
                .filter(reading -> !reading.getReadingDate().isBefore(firstLowReading.getReadingDate()))
                .count());
        incident.setLastReminderAt(SNAPSHOT_CUTOFF);
        incident.setReminderCount(Math.max(1, remindersSent));
        incident.setResolved(false);
        incident.setMessage(String.format(
                Locale.ROOT,
                "PR at %.1f%% (lowest %.1f%% across %d readings since %s) — schedule panel cleaning.",
                incident.getLatestPr(),
                incident.getLowestPr(),
                incident.getAffectedReadingsCount(),
                incident.getReadingDate()));
        alertRepository.save(incident);
    }

    private void resolveUnexpectedOpenAlerts(SolarSite site) {
        alertRepository.findBySolarSite_IdOrderByReadingDateDesc(site.getId()).stream()
                .filter(alert -> !alert.isResolved())
                .forEach(alert -> {
                    alert.setResolved(true);
                    alertRepository.save(alert);
                });
    }

    private String locationFor(SiteDefinition definition) {
        return switch (definition.state()) {
            case "Telangana" -> "Hyderabad";
            case "Gujarat" -> "Surat";
            case "Maharashtra" -> "Pune";
            case "Karnataka" -> "Bengaluru";
            case "Tamil Nadu" -> "Coimbatore";
            case "Rajasthan" -> "Jodhpur";
            default -> "India";
        };
    }

    private double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private double round(double value, int places) {
        double factor = Math.pow(10.0, places);
        return Math.round(value * factor) / factor;
    }

    private record SiteDefinition(
            String ownerUsername,
            String siteName,
            String state,
            double capacityKw,
            ReminderCadence reminderCadence,
            PerformanceProfile profile,
            int noiseSeed) {
    }

    private record ReadingKey(LocalDate date, LocalTime time) {
    }

    private enum PerformanceProfile {
        CLEAN_RECOVERY,
        GRADUAL_SOILING,
        COMMERCIAL,
        HIGH_PERFORMANCE,
        MODERATE,
        HEAVY_SOILING
    }
}
