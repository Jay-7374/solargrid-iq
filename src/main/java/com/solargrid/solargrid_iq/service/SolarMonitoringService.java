package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.dto.AdminDashboardData;
import com.solargrid.solargrid_iq.dto.AdminComparisonPeriod;
import com.solargrid.solargrid_iq.dto.AdminSiteSummary;
import com.solargrid.solargrid_iq.dto.AdminStateComparisonReport;
import com.solargrid.solargrid_iq.dto.AnalysisReport;
import com.solargrid.solargrid_iq.dto.AnalysisTimeframe;
import com.solargrid.solargrid_iq.dto.PortfolioAnalysis;
import com.solargrid.solargrid_iq.dto.PortfolioDashboard;
import com.solargrid.solargrid_iq.dto.PortfolioSiteSummary;
import com.solargrid.solargrid_iq.dto.PeriodAnalysis;
import com.solargrid.solargrid_iq.dto.StateEnergySummary;
import com.solargrid.solargrid_iq.dto.StateComparisonRow;
import com.solargrid.solargrid_iq.model.*;
import com.solargrid.solargrid_iq.repository.*;
import com.solargrid.solargrid_iq.util.IndianStates;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

@Service
public class SolarMonitoringService {
    private static final DateTimeFormatter READING_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Kolkata");
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Kolkata");
    private final SolarSiteRepository siteRepo;
    private final DailyReadingRepository readingRepo;
    private final AlertLogRepository alertRepo;
    private final AppUserRepository userRepo;

    public SolarMonitoringService(SolarSiteRepository siteRepo,
            DailyReadingRepository readingRepo,
            AlertLogRepository alertRepo,
            AppUserRepository userRepo) {
        this.siteRepo = siteRepo;
        this.readingRepo = readingRepo;
        this.alertRepo = alertRepo;
        this.userRepo = userRepo;
    }

    public DailyReading recordReading(Long siteId, LocalDate date, double energyKwh, double irradiance) {
        return recordReading(siteId, date, LocalTime.now().truncatedTo(ChronoUnit.MINUTES), energyKwh, irradiance);
    }

    public DailyReading recordReading(
            Long siteId, LocalDate date, LocalTime readingTime, double energyKwh, double irradiance) {
        SolarSite site = siteRepo.findById(siteId).orElseThrow();
        return recordReading(site, date, readingTime, energyKwh, irradiance);
    }

    public Optional<DailyReading> recordReadingForOwner(
            Long ownerId, Long siteId, LocalDate date, double energyKwh, double irradiance) {
        return siteRepo.findByIdAndOwner_Id(siteId, ownerId)
                .map(site -> recordReading(
                        site, date, LocalTime.now().truncatedTo(ChronoUnit.MINUTES), energyKwh, irradiance));
    }

    private DailyReading recordReading(
            SolarSite site, LocalDate date, LocalTime readingTime, double energyKwh, double irradiance) {
        double expectedKwh = site.getCapacityKw() * irradiance;
        double pr = expectedKwh > 0 ? Math.round((energyKwh / expectedKwh) * 1000.0) / 10.0 : 0.0;

        DailyReading reading = new DailyReading();
        reading.setSolarSite(site);
        reading.setReadingDate(date);
        reading.setReadingTime(readingTime == null
                ? LocalTime.now().truncatedTo(ChronoUnit.MINUTES)
                : readingTime);
        reading.setEnergyKwh(energyKwh);
        reading.setIrradiance(irradiance);
        reading.setPerformanceRatio(pr);
        DailyReading saved = readingRepo.save(reading);

        return saved;
    }

    public SolarSite addSiteForOwner(
            Long ownerId, String siteName, double capacityKw, String location, String state) {
        return addSiteForOwner(ownerId, siteName, capacityKw, location, state, ReminderCadence.WEEKLY);
    }

    public SolarSite addSiteForOwner(
            Long ownerId,
            String siteName,
            double capacityKw,
            String location,
            String state,
            ReminderCadence reminderCadence) {
        validateSite(siteName, capacityKw, location, state);
        AppUser owner = userRepo.findById(ownerId).orElseThrow();
        SolarSite site = new SolarSite(siteName.trim(), capacityKw, location.trim(), state, owner);
        site.setReminderCadence(reminderCadence);
        return siteRepo.save(site);
    }

    public Optional<SolarSite> updateSiteForOwner(
            Long ownerId, Long siteId, String siteName, double capacityKw, String location, String state) {
        return updateSiteForOwner(ownerId, siteId, siteName, capacityKw, location, state, null);
    }

    public Optional<SolarSite> updateSiteForOwner(
            Long ownerId,
            Long siteId,
            String siteName,
            double capacityKw,
            String location,
            String state,
            ReminderCadence reminderCadence) {
        validateSite(siteName, capacityKw, location, state);
        return siteRepo.findByIdAndOwner_Id(siteId, ownerId).map(site -> {
            site.setSiteName(siteName.trim());
            site.setCapacityKw(capacityKw);
            site.setLocation(location.trim());
            site.setState(state);
            if (reminderCadence != null) {
                site.setReminderCadence(reminderCadence);
            }
            return siteRepo.save(site);
        });
    }

    private void validateSite(String siteName, double capacityKw, String location, String state) {
        if (siteName == null || siteName.isBlank() || location == null || location.isBlank()) {
            throw new IllegalArgumentException("Site name and location are required.");
        }
        if (!Double.isFinite(capacityKw) || capacityKw <= 0) {
            throw new IllegalArgumentException("Capacity must be greater than zero.");
        }
        if (!IndianStates.contains(state)) {
            throw new IllegalArgumentException("Select a valid Indian state.");
        }
    }

    public List<SolarSite> getSitesForOwner(Long ownerId) {
        return siteRepo.findAllByOwner_IdOrderBySiteNameAsc(ownerId);
    }

    public Optional<SolarSite> getSiteForOwner(Long ownerId, Long siteId) {
        return siteRepo.findByIdAndOwner_Id(siteId, ownerId);
    }

    public Optional<SolarSite> getSiteForTelemetry(Long siteId) {
        return siteRepo.findById(siteId);
    }

    public Optional<SolarSite> getSiteForAdmin(Long siteId) {
        return siteRepo.findById(siteId);
    }

    public List<DailyReading> getReadingsForAdmin(Long siteId) {
        return readingRepo.findBySolarSite_IdOrderByReadingDateDescReadingTimeDescIdDesc(siteId);
    }

    public List<AlertLog> getAlertsForAdmin(Long siteId) {
        return alertRepo.findBySolarSite_IdOrderByReadingDateDesc(siteId);
    }

    public List<DailyReading> getReadingsForOwner(Long ownerId, Long siteId, boolean ascending) {
        return ascending
                ? readingRepo.findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateAscReadingTimeAscIdAsc(siteId, ownerId)
                : readingRepo.findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateDescReadingTimeDescIdDesc(siteId, ownerId);
    }

    public List<AlertLog> getActiveAlertsForOwner(Long ownerId, Long siteId) {
        return alertRepo.findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(
                siteId, ownerId);
    }

    public List<AlertLog> getActiveAlertsForOwner(Long ownerId, Long siteId, LocalDateTime cutoff) {
        return alertRepo.findActiveVisibleBySiteAndOwner(
                siteId, ownerId, cutoff, cutoff.toLocalDate());
    }

    public List<DailyReading> getReadingsForOwner(Long ownerId, Long siteId, boolean ascending, LocalDateTime cutoff) {
        return ascending
                ? readingRepo.findVisibleBySiteAndOwnerAscending(
                        siteId, ownerId, cutoff, cutoff.toLocalDate(), cutoff.toLocalTime())
                : readingRepo.findVisibleBySiteAndOwnerDescending(
                        siteId, ownerId, cutoff, cutoff.toLocalDate(), cutoff.toLocalTime());
    }

    public Optional<AnalysisReport> getAnalysisForOwner(
            Long ownerId,
            Long siteId,
            AnalysisTimeframe timeframe,
            LocalDate from,
            LocalDate to) {
        return siteRepo.findByIdAndOwner_Id(siteId, ownerId).map(site -> {
            List<DailyReading> readings = readingRepo
                    .findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateAscReadingTimeAscIdAsc(siteId, ownerId)
                    .stream()
                    .filter(reading -> isInDateRange(reading.getReadingDate(), from, to))
                    .toList();
            List<AlertLog> alerts = alertRepo
                    .findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateDesc(siteId, ownerId)
                    .stream()
                    .filter(alert -> isInDateRange(alert.getReadingDate(), from, to))
                    .toList();
            return buildAnalysisReport(site, readings, alerts, timeframe);
        });
    }

    public PortfolioDashboard getPortfolioDashboardForOwner(Long ownerId, LocalDateTime cutoff) {
        List<DailyReading> readings = readingRepo
                .findVisibleByOwner(ownerId, cutoff, cutoff.toLocalDate(), cutoff.toLocalTime());
        List<AlertLog> activeAlerts = alertRepo.findActiveVisibleByOwner(ownerId, cutoff, cutoff.toLocalDate());
        LocalDate latestDate = readings.stream()
                .map(DailyReading::getReadingDate)
                .filter(date -> date != null)
                .max(LocalDate::compareTo)
                .orElse(null);
        if (latestDate == null) {
            return new PortfolioDashboard(readings, activeAlerts, null, 0.0, 0.0, List.of(), List.of());
        }

        TreeMap<ReadingTimestamp, EnergyAccumulator> byTimestamp = new TreeMap<>();
        double actualEnergy = 0.0;
        double expectedEnergy = 0.0;
        for (DailyReading reading : readings) {
            if (!latestDate.equals(reading.getReadingDate())) {
                continue;
            }
            double expected = reading.getSolarSite().getCapacityKw() * reading.getIrradiance();
            actualEnergy += reading.getEnergyKwh();
            expectedEnergy += expected;
            ReadingTimestamp timestamp = new ReadingTimestamp(reading.getReadingDate(), reading.getReadingTime());
            byTimestamp.computeIfAbsent(timestamp, ignored -> new EnergyAccumulator())
                    .add(reading.getEnergyKwh(), expected);
        }

        List<String> chartDates = new ArrayList<>();
        List<Double> chartPrs = new ArrayList<>();
        byTimestamp.forEach((timestamp, values) -> {
            chartDates.add(timestamp.label());
            chartPrs.add(values.performanceRatio());
        });
        return new PortfolioDashboard(
                readings,
                activeAlerts,
                latestDate,
                actualEnergy,
                expectedEnergy <= 0.0 ? 0.0 : actualEnergy / expectedEnergy * 100.0,
                chartDates,
                chartPrs);
    }

    public PortfolioAnalysis getPortfolioAnalysisForOwner(
            Long ownerId,
            AnalysisTimeframe timeframe,
            LocalDate from,
            LocalDate to) {
        List<SolarSite> sites = siteRepo.findAllByOwner_IdOrderBySiteNameAsc(ownerId);
        if (sites.isEmpty()) {
            return PortfolioAnalysis.empty();
        }

        Map<Long, PortfolioSiteAccumulator> siteTotals = new LinkedHashMap<>();
        Map<Long, Double> capacities = new LinkedHashMap<>();
        sites.forEach(site -> {
            siteTotals.put(site.getId(), new PortfolioSiteAccumulator());
            capacities.put(site.getId(), site.getCapacityKw());
        });

        List<DailyReading> readings = readingRepo
                .findAllBySolarSite_Owner_IdOrderByReadingDateDescReadingTimeDescIdDesc(ownerId);
        List<DailyReading> rangedReadings = readings.stream()
                .filter(reading -> isInDateRange(reading.getReadingDate(), from, to))
                .toList();
        List<AlertLog> alerts = alertRepo.findAllBySolarSite_Owner_IdOrderByReadingDateDesc(ownerId);
        List<AlertLog> rangedAlerts = alerts.stream()
                .filter(alert -> isInDateRange(alert.getReadingDate(), from, to))
                .toList();
        List<AlertLog> activeAlerts = alertRepo
                .findAllBySolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(ownerId);

        Map<String, PeriodAccumulator> grouped = new LinkedHashMap<>();
        double totalEnergy = 0.0;
        double totalExpectedEnergy = 0.0;
        long lowPrEvents = 0;
        for (DailyReading reading : rangedReadings) {
            if (reading.getReadingDate() == null) {
                continue;
            }
            Long readingSiteId = reading.getSolarSite().getId();
            Double capacity = capacities.get(readingSiteId);
            PortfolioSiteAccumulator siteTotal = siteTotals.get(readingSiteId);
            if (capacity == null || siteTotal == null) {
                continue;
            }
            double expected = capacity * reading.getIrradiance();
            siteTotal.add(reading, expected);
            PeriodAccumulator accumulator = grouped.computeIfAbsent(
                    periodLabel(reading.getReadingDate(), timeframe), ignored -> new PeriodAccumulator());
            accumulator.add(reading, capacity);
            totalEnergy += reading.getEnergyKwh();
            totalExpectedEnergy += expected;
            if (reading.getPerformanceRatio() < 75.0) {
                lowPrEvents++;
            }
        }

        for (AlertLog alert : rangedAlerts) {
            if (alert.getReadingDate() == null) {
                continue;
            }
            grouped.computeIfAbsent(periodLabel(alert.getReadingDate(), timeframe), ignored -> new PeriodAccumulator())
                    .addAlert(alert.isResolved());
        }

        List<PeriodAnalysis> periods = grouped.entrySet().stream()
                .map(entry -> entry.getValue().toPeriodAnalysis(entry.getKey(), true))
                .toList();
        String bestPeriod = periods.stream()
                .filter(period -> period.readingCount() > 0)
                .max(Comparator.comparingDouble(PeriodAnalysis::averagePerformanceRatio))
                .map(PeriodAnalysis::label)
                .orElse("—");
        String worstPeriod = periods.stream()
                .filter(period -> period.readingCount() > 0)
                .min(Comparator.comparingDouble(PeriodAnalysis::averagePerformanceRatio))
                .map(PeriodAnalysis::label)
                .orElse("—");
        AnalysisReport report = new AnalysisReport(
                periods,
                totalEnergy,
                totalExpectedEnergy,
                totalExpectedEnergy <= 0.0 ? 0.0 : totalEnergy / totalExpectedEnergy * 100.0,
                lowPrEvents,
                rangedAlerts.size(),
                rangedAlerts.stream().filter(AlertLog::isResolved).count(),
                bestPeriod,
                worstPeriod);

        Map<Long, Long> activeAlertsBySite = new LinkedHashMap<>();
        activeAlerts.forEach(alert -> activeAlertsBySite.merge(
                alert.getSolarSite().getId(), 1L, Long::sum));
        List<PortfolioSiteSummary> siteSummaries = sites.stream()
                .map(site -> siteTotals.get(site.getId()).toSummary(
                        site, activeAlertsBySite.getOrDefault(site.getId(), 0L)))
                .toList();
        double totalCapacity = sites.stream().mapToDouble(SolarSite::getCapacityKw).sum();
        return new PortfolioAnalysis(report, siteSummaries, sites.size(), totalCapacity);
    }

    private AnalysisReport buildAnalysisReport(
            SolarSite site,
            List<DailyReading> readings,
            List<AlertLog> alerts,
            AnalysisTimeframe timeframe) {
        Map<String, PeriodAccumulator> grouped = new LinkedHashMap<>();
        double totalEnergy = 0.0;
        double totalExpectedEnergy = 0.0;
        double totalPr = 0.0;
        long lowPrEvents = 0;

        for (DailyReading reading : readings) {
            LocalDate readingDate = reading.getReadingDate();
            if (readingDate == null) {
                continue;
            }
            String label = periodLabel(readingDate, timeframe);
            PeriodAccumulator accumulator = grouped.computeIfAbsent(label, ignored -> new PeriodAccumulator());
            accumulator.add(reading, site.getCapacityKw());
            totalEnergy += reading.getEnergyKwh();
            totalExpectedEnergy += site.getCapacityKw() * reading.getIrradiance();
            totalPr += reading.getPerformanceRatio();
            if (reading.getPerformanceRatio() < 75.0) {
                lowPrEvents++;
            }
        }

        for (AlertLog alert : alerts) {
            if (alert.getReadingDate() == null) {
                continue;
            }
            PeriodAccumulator accumulator = grouped.computeIfAbsent(
                    periodLabel(alert.getReadingDate(), timeframe), ignored -> new PeriodAccumulator());
            accumulator.alertCount++;
            if (alert.isResolved()) {
                accumulator.resolvedAlertCount++;
            }
        }

        List<PeriodAnalysis> periods = grouped.entrySet().stream()
                .map(entry -> entry.getValue().toPeriodAnalysis(entry.getKey(), false))
                .toList();
        String bestPeriod = periods.stream()
                .filter(period -> period.readingCount() > 0)
                .max(Comparator.comparingDouble(PeriodAnalysis::averagePerformanceRatio))
                .map(PeriodAnalysis::label)
                .orElse("—");
        String worstPeriod = periods.stream()
                .filter(period -> period.readingCount() > 0)
                .min(Comparator.comparingDouble(PeriodAnalysis::averagePerformanceRatio))
                .map(PeriodAnalysis::label)
                .orElse("—");

        return new AnalysisReport(
                periods,
                totalEnergy,
                totalExpectedEnergy,
                readings.isEmpty() ? 0.0 : totalPr / readings.size(),
                lowPrEvents,
                alerts.size(),
                alerts.stream().filter(AlertLog::isResolved).count(),
                bestPeriod,
                worstPeriod);
    }

    private boolean isInDateRange(LocalDate date, LocalDate from, LocalDate to) {
        return date != null
                && (from == null || !date.isBefore(from))
                && (to == null || !date.isAfter(to));
    }

    private String periodLabel(LocalDate date, AnalysisTimeframe timeframe) {
        return switch (timeframe) {
            case DAILY -> date.toString();
            case WEEKLY -> {
                WeekFields iso = WeekFields.ISO;
                yield "%04d-W%02d".formatted(date.get(iso.weekBasedYear()), date.get(iso.weekOfWeekBasedYear()));
            }
            case MONTHLY -> "%04d-%02d".formatted(date.getYear(), date.getMonthValue());
            case YEARLY -> "%04d".formatted(date.getYear());
        };
    }

    private static final class PeriodAccumulator {
        private long readingCount;
        private double irradiance;
        private double energy;
        private double expectedEnergy;
        private double performanceRatio;
        private double minimumPerformanceRatio = Double.POSITIVE_INFINITY;
        private double maximumPerformanceRatio = Double.NEGATIVE_INFINITY;
        private final Set<LocalDate> lowPrDates = new HashSet<>();
        private long alertCount;
        private long resolvedAlertCount;

        private void add(DailyReading reading, double capacityKw) {
            readingCount++;
            irradiance += reading.getIrradiance();
            energy += reading.getEnergyKwh();
            expectedEnergy += capacityKw * reading.getIrradiance();
            double pr = reading.getPerformanceRatio();
            performanceRatio += pr;
            minimumPerformanceRatio = Math.min(minimumPerformanceRatio, pr);
            maximumPerformanceRatio = Math.max(maximumPerformanceRatio, pr);
            if (pr < 75.0 && reading.getReadingDate() != null) {
                lowPrDates.add(reading.getReadingDate());
            }
        }

        private void addAlert(boolean resolved) {
            alertCount++;
            if (resolved) {
                resolvedAlertCount++;
            }
        }

        private PeriodAnalysis toPeriodAnalysis(String label, boolean weightedPr) {
            return new PeriodAnalysis(
                    label,
                    readingCount,
                    readingCount == 0 ? 0.0 : irradiance / readingCount,
                    energy,
                    expectedEnergy,
                    readingCount == 0
                            ? 0.0
                            : weightedPr
                                    ? expectedEnergy <= 0.0 ? 0.0 : energy / expectedEnergy * 100.0
                                    : performanceRatio / readingCount,
                    readingCount == 0 ? 0.0 : minimumPerformanceRatio,
                    readingCount == 0 ? 0.0 : maximumPerformanceRatio,
                    lowPrDates.size(),
                    alertCount,
                    resolvedAlertCount);
        }
    }

    private static final class PortfolioSiteAccumulator {
        private double actualEnergy;
        private double expectedEnergy;
        private double weightedPr;
        private long readingCount;

        private void add(DailyReading reading, double expected) {
            actualEnergy += reading.getEnergyKwh();
            expectedEnergy += expected;
            weightedPr += reading.getPerformanceRatio();
            readingCount++;
        }

        private PortfolioSiteSummary toSummary(SolarSite site, long activeAlertCount) {
            double averagePr = expectedEnergy > 0.0
                    ? actualEnergy / expectedEnergy * 100.0
                    : readingCount == 0 ? 0.0 : weightedPr / readingCount;
            return new PortfolioSiteSummary(
                    site.getId(),
                    site.getSiteName(),
                    site.getState(),
                    site.getCapacityKw(),
                    actualEnergy,
                    expectedEnergy,
                    averagePr,
                    activeAlertCount);
        }
    }

    private record ReadingTimestamp(LocalDate date, LocalTime time) implements Comparable<ReadingTimestamp> {
        @Override
        public int compareTo(ReadingTimestamp other) {
            int dateComparison = date.compareTo(other.date);
            if (dateComparison != 0) {
                return dateComparison;
            }
            if (time == null) {
                return other.time == null ? 0 : -1;
            }
            return other.time == null ? 1 : time.compareTo(other.time);
        }

        private String label() {
            return date + (time == null ? "" : " " + time.format(READING_TIME_FORMATTER));
        }
    }

    private static final class EnergyAccumulator {
        private double actualEnergy;
        private double expectedEnergy;

        private void add(double actual, double expected) {
            actualEnergy += actual;
            expectedEnergy += expected;
        }

        private double performanceRatio() {
            return expectedEnergy <= 0.0 ? 0.0 : actualEnergy / expectedEnergy * 100.0;
        }
    }

    @Transactional
    public Optional<AlertLog> resolveAlertForOwner(Long ownerId, Long alertId) {
        return alertRepo.findByIdAndSolarSite_Owner_Id(alertId, ownerId).map(alert -> {
            if (alert.isResolved() || alert.getServiceStatus() != MaintenanceServiceStatus.OPEN) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an open alert can be self-resolved.");
            }
            alert.setResolved(true);
            alert.setServiceStatus(MaintenanceServiceStatus.RESOLVED);
            alert.setResolvedAt(LocalDateTime.now(SERVICE_ZONE));
            alert.setResolvedBy(AlertResolvedBy.USER);
            return alertRepo.save(alert);
        });
    }

    @Transactional
    public Optional<AlertLog> requestMaintenanceForOwner(Long ownerId, Long alertId) {
        return alertRepo.findByIdAndSolarSite_Owner_Id(alertId, ownerId).map(alert -> {
            if (alert.isResolved() || alert.getServiceStatus() != MaintenanceServiceStatus.OPEN) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This alert is already in a service workflow.");
            }
            alert.setServiceStatus(MaintenanceServiceStatus.PENDING);
            alert.setRequestedAt(LocalDateTime.now(SERVICE_ZONE));
            return alertRepo.save(alert);
        });
    }

    @Transactional
    public AlertLog acceptMaintenanceRequest(Long alertId) {
        AlertLog alert = findUnresolvedAlert(alertId);
        requireStatus(alert, MaintenanceServiceStatus.PENDING);
        alert.setServiceStatus(MaintenanceServiceStatus.ACCEPTED);
        alert.setAcceptedAt(LocalDateTime.now(SERVICE_ZONE));
        return alertRepo.save(alert);
    }

    @Transactional
    public AlertLog markMaintenanceWorking(Long alertId) {
        AlertLog alert = findUnresolvedAlert(alertId);
        if (alert.getServiceStatus() != MaintenanceServiceStatus.PENDING
                && alert.getServiceStatus() != MaintenanceServiceStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending or accepted requests can be marked working.");
        }
        alert.setServiceStatus(MaintenanceServiceStatus.WORKING);
        alert.setWorkingAt(LocalDateTime.now(SERVICE_ZONE));
        return alertRepo.save(alert);
    }

    @Transactional
    public AlertLog resolveAlertForAdmin(Long alertId) {
        AlertLog alert = findUnresolvedAlert(alertId);
        alert.setResolved(true);
        alert.setServiceStatus(MaintenanceServiceStatus.RESOLVED);
        alert.setResolvedAt(LocalDateTime.now(SERVICE_ZONE));
        alert.setResolvedBy(AlertResolvedBy.ADMIN);
        return alertRepo.save(alert);
    }

    private AlertLog findUnresolvedAlert(Long alertId) {
        AlertLog alert = alertRepo.findById(alertId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (alert.isResolved()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This alert is already resolved.");
        }
        return alert;
    }

    private void requireStatus(AlertLog alert, MaintenanceServiceStatus expected) {
        if (alert.getServiceStatus() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The maintenance request is not in the expected state.");
        }
    }

    @Transactional(readOnly = true)
    public List<AlertLog> getMaintenanceQueue() {
        return alertRepo.findByResolvedFalseAndServiceStatusInOrderByRequestedAtAscIdAsc(
                List.of(
                        MaintenanceServiceStatus.PENDING,
                        MaintenanceServiceStatus.ACCEPTED,
                        MaintenanceServiceStatus.WORKING));
    }

    public AdminDashboardData getAdminDashboard(String stateFilter) {
        String selectedState = stateFilter == null || stateFilter.isBlank() ? null : normalizeState(stateFilter);

        List<SolarSite> allSites = siteRepo.findAll();
        List<SolarSite> visibleSites = selectedState == null
                ? allSites
                : allSites.stream()
                        .filter(site -> normalizeState(site.getState()).equals(selectedState))
                        .sorted(Comparator.comparing(SolarSite::getSiteName, Comparator.nullsLast(String::compareTo)))
                        .toList();
        List<String> states = IndianStates.ALL;

        Map<String, Double> energyByState = new LinkedHashMap<>();
        states.forEach(state -> energyByState.put(state, 0.0));
        for (StateEnergySummary summary : readingRepo.summarizeEnergyByState()) {
            energyByState.put(summary.state(), summary.energyKwh());
        }
        List<StateEnergySummary> stateSummaries = new ArrayList<>();
        energyByState.forEach((state, energy) -> stateSummaries.add(new StateEnergySummary(state, energy)));

        List<AdminSiteSummary> siteSummaries = visibleSites.stream().map(site -> {
            List<DailyReading> latestReadings = readingRepo
                    .findBySolarSite_IdOrderByReadingDateDescReadingTimeDescIdDesc(site.getId());
            Double latestPr = latestReadings.isEmpty()
                    ? null
                    : latestReadings.get(0).getPerformanceRatio();
            return new AdminSiteSummary(
                    site.getId(),
                    site.getSiteName(),
                    site.getOwner().getUsername(),
                    site.getState(),
                    site.getCapacityKw(),
                    latestPr,
                    alertRepo.countBySolarSite_IdAndResolvedFalse(site.getId()));
        }).toList();

        double nationalCapacity = allSites.stream().mapToDouble(SolarSite::getCapacityKw).sum();
        double nationalEnergy = Optional.ofNullable(readingRepo.sumAllEnergyKwh()).orElse(0.0);
        double selectedStateEnergy = selectedState == null
                ? nationalEnergy
                : readingRepo.findAll().stream()
                        .filter(reading -> reading.getSolarSite() != null
                                && normalizeState(reading.getSolarSite().getState()).equals(selectedState))
                        .mapToDouble(DailyReading::getEnergyKwh)
                        .sum();
        return new AdminDashboardData(
                nationalCapacity,
                nationalEnergy,
                selectedState,
                selectedStateEnergy,
                states,
                stateSummaries,
                siteSummaries);
    }

    @Transactional(readOnly = true)
    public AdminStateComparisonReport getAdminStateComparison(
            AdminComparisonPeriod period, LocalDate from, LocalDate to) {
        if (period == null) {
            throw new IllegalArgumentException("A reporting period is required.");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("The start date must be on or before the end date.");
        }

        AdminComparisonPeriod.DateRange range = period.dateRange(LocalDate.now(REPORT_ZONE), from, to);
        List<SolarSite> sites = siteRepo.findAll();
        Map<String, StateAccumulator> byState = new TreeMap<>();
        Map<Long, String> stateBySiteId = new LinkedHashMap<>();
        for (SolarSite site : sites) {
            String state = normalizeState(site.getState());
            StateAccumulator accumulator = byState.computeIfAbsent(state, ignored -> new StateAccumulator());
            accumulator.addSite(site);
            if (site.getId() != null) {
                stateBySiteId.put(site.getId(), state);
            }
        }

        for (DailyReading reading : readingRepo.findAll()) {
            if (reading.getSolarSite() == null || !isInDateRange(reading.getReadingDate(), range.from(), range.to())) {
                continue;
            }
            String state = normalizeState(reading.getSolarSite().getState());
            StateAccumulator accumulator = byState.computeIfAbsent(state, ignored -> new StateAccumulator());
            accumulator.addReading(reading, reading.getSolarSite().getCapacityKw());
        }

        for (AlertLog alert : alertRepo.findByResolvedFalseOrderByReadingDateAscIdAsc()) {
            if (!alert.isResolved() && alert.getSolarSite() != null) {
                String state = stateBySiteId.getOrDefault(
                        alert.getSolarSite().getId(), normalizeState(alert.getSolarSite().getState()));
                byState.computeIfAbsent(state, ignored -> new StateAccumulator()).addActiveAlert();
            }
        }

        List<StateComparisonRow> rows = byState.entrySet().stream()
                .filter(entry -> entry.getValue().sitesCount > 0)
                .map(entry -> entry.getValue().toRow(entry.getKey()))
                .toList();
        long siteCount = rows.stream().mapToLong(StateComparisonRow::sitesCount).sum();
        long readingsCount = byState.values().stream()
                .filter(accumulator -> accumulator.sitesCount > 0)
                .mapToLong(StateAccumulator::readingsCount)
                .sum();
        double capacity = rows.stream().mapToDouble(StateComparisonRow::totalCapacityKw).sum();
        double actual = rows.stream().mapToDouble(StateComparisonRow::actualEnergyKwh).sum();
        double ideal = rows.stream().mapToDouble(StateComparisonRow::idealCleanBaselineKwh).sum();
        long activeAlerts = rows.stream().mapToLong(StateComparisonRow::activeAlertsCount).sum();
        return new AdminStateComparisonReport(
                period.parameterValue(),
                range.from(),
                range.to(),
                rows.size(),
                siteCount,
                readingsCount,
                capacity,
                actual,
                ideal,
                Math.max(0.0, ideal - actual),
                ideal == 0.0 ? 0.0 : actual / ideal * 100.0,
                activeAlerts,
                rows);
    }

    private String normalizeState(String state) {
        return state == null || state.isBlank() ? "Unspecified" : state.trim();
    }

    private static final class StateAccumulator {
        private final Set<Long> ownerIds = new HashSet<>();
        private long sitesCount;
        private long activeAlertsCount;
        private double totalCapacityKw;
        private double actualEnergyKwh;
        private double idealCleanBaselineKwh;
        private long readingsCount;

        private void addSite(SolarSite site) {
            sitesCount++;
            totalCapacityKw += site.getCapacityKw();
            if (site.getOwner() != null && site.getOwner().getId() != null) {
                ownerIds.add(site.getOwner().getId());
            }
        }

        private void addReading(DailyReading reading, double capacityKw) {
            readingsCount++;
            actualEnergyKwh += reading.getEnergyKwh();
            idealCleanBaselineKwh += capacityKw * reading.getIrradiance();
        }

        private void addActiveAlert() {
            activeAlertsCount++;
        }

        private long readingsCount() {
            return readingsCount;
        }

        private StateComparisonRow toRow(String state) {
            return new StateComparisonRow(
                    state,
                    ownerIds.size(),
                    sitesCount,
                    totalCapacityKw,
                    actualEnergyKwh,
                    idealCleanBaselineKwh,
                    Math.max(0.0, idealCleanBaselineKwh - actualEnergyKwh),
                    idealCleanBaselineKwh == 0.0 ? 0.0 : actualEnergyKwh / idealCleanBaselineKwh * 100.0,
                    activeAlertsCount);
        }
    }
}
