package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.dto.AnalysisTimeframe;
import com.solargrid.solargrid_iq.dto.AdminComparisonPeriod;
import com.solargrid.solargrid_iq.dto.PortfolioAnalysis;
import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.AlertLog;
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
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import com.solargrid.solargrid_iq.service.DashboardSnapshotService;
import com.solargrid.solargrid_iq.service.DailyDashboardSnapshotScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SolarMonitoringAnalysisTest {
    private static final Long OWNER_ID = 7L;
    private static final Long SITE_ID = 11L;
    private final SolarSiteRepository siteRepository = mock(SolarSiteRepository.class);
    private final DailyReadingRepository readingRepository = mock(DailyReadingRepository.class);
    private final AlertLogRepository alertRepository = mock(AlertLogRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final SolarMonitoringService service = new SolarMonitoringService(
            siteRepository, readingRepository, alertRepository, userRepository);
    private final SolarSite site = new SolarSite("Test site", 10.0, "Test location");

    @BeforeEach
    void setUp() {
        when(siteRepository.findByIdAndOwner_Id(SITE_ID, OWNER_ID)).thenReturn(Optional.of(site));
    }

    @Test
    void dailyRollupIncludesExpectedEnergyPrExtremesAndNullReadingTimes() {
        DailyReading first = reading(LocalDate.of(2026, 12, 1), null, 42.0, 5.0, 84.0);
        DailyReading second = reading(
                LocalDate.of(2026, 12, 1), LocalTime.of(12, 0), 30.0, 5.0, 60.0);
        AlertLog alert = new AlertLog(site, LocalDate.of(2026, 12, 1), "Low PR");
        alert.setResolved(true);
        givenData(List.of(first, second), List.of(alert));

        var report = service.getAnalysisForOwner(
                OWNER_ID, SITE_ID, AnalysisTimeframe.DAILY, null, null).orElseThrow();

        assertEquals(1, report.periods().size());
        var day = report.periods().get(0);
        assertEquals("2026-12-01", day.label());
        assertEquals(2, day.readingCount());
        assertEquals(5.0, day.averageIrradiance(), 0.001);
        assertEquals(72.0, day.actualEnergyKwh(), 0.001);
        assertEquals(100.0, day.expectedEnergyKwh(), 0.001);
        assertEquals(72.0, day.averagePerformanceRatio(), 0.001);
        assertEquals(60.0, day.minimumPerformanceRatio(), 0.001);
        assertEquals(84.0, day.maximumPerformanceRatio(), 0.001);
        assertEquals(1, day.lowPrDays());
        assertEquals(1, day.alertCount());
        assertEquals(1, report.resolvedCleaningCount());
        assertEquals(28.0, report.soilingLossKwh(), 0.001);
    }

    @Test
    void weeklyRollupUsesIsoWeekKeysAndCountsAlerts() {
        LocalDate thursday = LocalDate.of(2026, 12, 31);
        LocalDate friday = LocalDate.of(2027, 1, 1);
        givenData(
                List.of(reading(thursday, null, 20.0, 4.0, 50.0),
                        reading(friday, null, 30.0, 5.0, 60.0)),
                List.of(new AlertLog(site, thursday, "Low PR")));

        var report = service.getAnalysisForOwner(
                OWNER_ID, SITE_ID, AnalysisTimeframe.WEEKLY, null, null).orElseThrow();

        assertEquals(1, report.periods().size());
        var week = report.periods().get(0);
        assertEquals("2026-W53", week.label());
        assertEquals(2, week.readingCount());
        assertEquals(50.0, week.actualEnergyKwh(), 0.001);
        assertEquals(55.0, week.averagePerformanceRatio(), 0.001);
        assertEquals(1, week.alertCount());
    }

    @Test
    void monthlyAndYearlyRollupsUseTheirOwnPeriodKeysAndAggregateTargets() {
        LocalDate dec = LocalDate.of(2026, 12, 4);
        LocalDate jan = LocalDate.of(2027, 1, 4);
        DailyReading decLow = reading(dec, null, 30.0, 5.0, 60.0);
        DailyReading decLowSameDay = reading(dec, null, 25.0, 5.0, 50.0);
        DailyReading janHealthy = reading(jan, null, 40.0, 5.0, 80.0);
        AlertLog resolvedAlert = new AlertLog(site, dec, "Cleaned");
        resolvedAlert.setResolved(true);
        givenData(List.of(decLow, decLowSameDay, janHealthy), List.of(resolvedAlert));

        var monthly = service.getAnalysisForOwner(
                OWNER_ID, SITE_ID, AnalysisTimeframe.MONTHLY, null, null).orElseThrow();
        assertEquals(List.of("2026-12", "2027-01"),
                monthly.periods().stream().map(row -> row.label()).toList());
        assertEquals(100.0, monthly.periods().get(0).expectedEnergyKwh(), 0.001);
        assertEquals(55.0, monthly.periods().get(0).actualEnergyKwh(), 0.001);
        assertEquals(1, monthly.periods().get(0).lowPrDays());

        var yearly = service.getAnalysisForOwner(
                OWNER_ID, SITE_ID, AnalysisTimeframe.YEARLY, null, null).orElseThrow();
        assertEquals(List.of("2026", "2027"),
                yearly.periods().stream().map(row -> row.label()).toList());
        assertEquals(55.0, yearly.periods().get(0).actualEnergyKwh(), 0.001);
        assertEquals(1, yearly.periods().get(0).alertCount());
        assertEquals(1, yearly.periods().get(0).resolvedAlertCount());
    }

    @Test
    void portfolioDashboardAndAnalysisUseCapacityWeightedOwnerScopedTotals() {
        SolarSite east = site(21L, "East array", 10.0);
        SolarSite west = site(22L, "West array", 20.0);
        when(siteRepository.findAllByOwner_IdOrderBySiteNameAsc(OWNER_ID)).thenReturn(List.of(east, west));

        LocalDate date = LocalDate.of(2099, 1, 1);
        DailyReading eastReading = reading(east, date, LocalTime.of(10, 0), 40.0, 5.0, 80.0);
        DailyReading westReading = reading(west, date, LocalTime.of(10, 0), 50.0, 5.0, 50.0);
        LocalDateTime cutoff = LocalDateTime.of(2099, 1, 1, 23, 59);
        when(readingRepository.findVisibleByOwner(
                OWNER_ID, cutoff, cutoff.toLocalDate(), cutoff.toLocalTime()))
                .thenReturn(List.of(westReading, eastReading));
        when(readingRepository.findAllBySolarSite_Owner_IdOrderByReadingDateDescReadingTimeDescIdDesc(OWNER_ID))
                .thenReturn(List.of(westReading, eastReading));

        AlertLog eastAlert = new AlertLog(east, date, "Low PR");
        AlertLog westAlert = new AlertLog(west, date, "Low PR");
        when(alertRepository.findAllBySolarSite_Owner_IdOrderByReadingDateDesc(OWNER_ID))
                .thenReturn(List.of(eastAlert, westAlert));
        when(alertRepository.findActiveVisibleByOwner(
                OWNER_ID, cutoff, cutoff.toLocalDate()))
                .thenReturn(List.of(westAlert));
        when(alertRepository.findAllBySolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(OWNER_ID))
                .thenReturn(List.of(westAlert));
        when(alertRepository.findAllBySolarSite_Owner_IdOrderByReadingDateDesc(OWNER_ID))
                .thenReturn(List.of(eastAlert, westAlert));

        var dashboard = service.getPortfolioDashboardForOwner(OWNER_ID, cutoff);
        assertEquals(90.0, dashboard.latestDayEnergyKwh(), 0.001);
        assertEquals(60.0, dashboard.latestDayPerformanceRatio(), 0.001);
        assertEquals(List.of("2099-01-01 10:00"), dashboard.chartDates());
        assertEquals(List.of(60.0), dashboard.chartPerformanceRatios());
        assertEquals(1, dashboard.activeAlerts().size());

        PortfolioAnalysis portfolio = service.getPortfolioAnalysisForOwner(
                OWNER_ID, AnalysisTimeframe.DAILY, date, date);
        assertEquals(2, portfolio.siteCount());
        assertEquals(30.0, portfolio.totalCapacityKw(), 0.001);
        assertEquals(90.0, portfolio.report().actualEnergyKwh(), 0.001);
        assertEquals(150.0, portfolio.report().expectedEnergyKwh(), 0.001);
        assertEquals(60.0, portfolio.report().averagePerformanceRatio(), 0.001);
        assertEquals(2, portfolio.report().alertCount());
        assertEquals(2, portfolio.sites().size());
        assertEquals(1, portfolio.sites().get(1).activeAlertCount());
    }

    @Test
    void dashboardReadingQueriesUseTheSnapshotCutoffAndOwnerScope() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 12, 12, 16, 0);
        List<DailyReading> visible = List.of(reading(
                LocalDate.of(2026, 12, 12), LocalTime.of(15, 59), 10.0, 5.0, 20.0));
        when(readingRepository.findVisibleBySiteAndOwnerAscending(
                SITE_ID, OWNER_ID, cutoff, cutoff.toLocalDate(), cutoff.toLocalTime()))
                .thenReturn(visible);

        assertEquals(visible, service.getReadingsForOwner(OWNER_ID, SITE_ID, true, cutoff));
    }

    @Test
    void snapshotAggregatesLowPrReadingsIntoOneOpenIncident() {
        site.setId(SITE_ID);
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 16, 0);
        LocalDateTime cutoff = start.plusHours(1);
        SystemSyncState state = new SystemSyncState(start);
        SystemSyncStateRepository syncStateRepository = mock(SystemSyncStateRepository.class);
        when(syncStateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(state));

        DailyReading first = reading(site, start.toLocalDate(), LocalTime.NOON, 29.1, 5.0, 58.2);
        DailyReading second = reading(site, start.toLocalDate(), LocalTime.of(13, 0), 34.0, 5.0, 68.0);
        when(readingRepository.findLowPerformanceReadingsRecordedBetween(start, cutoff))
                .thenReturn(List.of(first, second));
        AlertLog[] openAlert = new AlertLog[1];
        when(alertRepository.findFirstBySolarSite_IdAndResolvedFalseOrderByReadingDateAscIdAsc(SITE_ID))
                .thenAnswer(invocation -> Optional.ofNullable(openAlert[0]));
        when(alertRepository.findByResolvedFalseOrderByReadingDateAscIdAsc())
                .thenAnswer(invocation -> openAlert[0] == null ? List.of() : List.of(openAlert[0]));
        when(alertRepository.save(any(AlertLog.class))).thenAnswer(invocation -> {
            openAlert[0] = invocation.getArgument(0);
            return openAlert[0];
        });

        DashboardSnapshotService snapshots = new DashboardSnapshotService(
                syncStateRepository, readingRepository, alertRepository);
        snapshots.fetchData(cutoff);

        assertEquals(2, openAlert[0].getAffectedReadingsCount());
        assertEquals(68.0, openAlert[0].getLatestPr(), 0.001);
        assertEquals(58.2, openAlert[0].getLowestPr(), 0.001);
        assertEquals(cutoff, openAlert[0].getLastReminderAt());
        assertEquals(1, openAlert[0].getReminderCount());
        assertTrue(openAlert[0].getMessage().contains("2 readings"));
        verify(alertRepository, times(2)).save(any(AlertLog.class));
    }

    @Test
    void weeklyAndMonthlyRemindersOnlyFireAfterTheirConfiguredIntervals() {
        assertReminderInterval(ReminderCadence.WEEKLY, 7);
        assertReminderInterval(ReminderCadence.MONTHLY, 30);
    }

    @Test
    void scheduledSnapshotRunsOnceDailyAtFourPmIndiaTime() throws Exception {
        Scheduled schedule = DailyDashboardSnapshotScheduler.class
                .getMethod("fetchAtFourPmIndiaTime")
                .getAnnotation(Scheduled.class);

        assertEquals("0 0 16 * * *", schedule.cron());
        assertEquals("Asia/Kolkata", schedule.zone());
    }

    @Test
    void adminStateComparisonAggregatesCapacityWeightedEnergyAndActiveAlerts() {
        AppUser ownerA = new AppUser("owner-a", "password", UserRole.USER);
        ownerA.setId(31L);
        AppUser ownerB = new AppUser("owner-b", "password", UserRole.USER);
        ownerB.setId(32L);
        SolarSite east = site(31L, "East A", 10.0, "Karnataka", ownerA);
        SolarSite eastSecond = site(32L, "East B", 30.0, "Karnataka", ownerA);
        SolarSite west = site(33L, "West", 20.0, " Maharashtra ", ownerB);
        SolarSite unregisteredForReport = site(34L, "Orphan reading", 100.0, "Unregistered State", ownerB);
        when(siteRepository.findAll()).thenReturn(List.of(east, eastSecond, west));

        LocalDate reportDate = LocalDate.now();
        when(readingRepository.findAll()).thenReturn(List.of(
                reading(east, reportDate, LocalTime.NOON, 25.0, 5.0, 50.0),
                reading(eastSecond, reportDate, LocalTime.NOON, 90.0, 5.0, 60.0),
                reading(west, reportDate, LocalTime.NOON, 90.0, 5.0, 90.0),
                reading(unregisteredForReport, reportDate, LocalTime.NOON, 500.0, 10.0, 50.0)));
        when(alertRepository.findByResolvedFalseOrderByReadingDateAscIdAsc()).thenReturn(List.of(
                new AlertLog(east, reportDate, "Open incident")));

        var report = service.getAdminStateComparison(
                AdminComparisonPeriod.ALL, reportDate, reportDate);

        assertEquals(2, report.totalStates());
        assertEquals(3, report.totalSites());
        assertEquals(60.0, report.totalCapacityKw(), 0.001);
        assertEquals(205.0, report.actualEnergyKwh(), 0.001);
        assertEquals(300.0, report.idealCleanBaselineKwh(), 0.001);
        assertEquals(95.0, report.soilingLossKwh(), 0.001);
        assertEquals(68.333, report.weightedAvgPr(), 0.001);
        assertEquals(1, report.activeAlertsCount());

        var karnataka = report.states().get(0);
        assertEquals("Karnataka", karnataka.state());
        assertEquals(1, karnataka.ownersCount());
        assertEquals(2, karnataka.sitesCount());
        assertEquals(40.0, karnataka.totalCapacityKw(), 0.001);
        assertEquals(115.0, karnataka.actualEnergyKwh(), 0.001);
        assertEquals(200.0, karnataka.idealCleanBaselineKwh(), 0.001);
        assertEquals(85.0, karnataka.soilingLossKwh(), 0.001);
        assertEquals(57.5, karnataka.weightedAvgPr(), 0.001);
        assertEquals(1, karnataka.activeAlertsCount());

        var maharashtra = report.states().get(1);
        assertEquals("Maharashtra", maharashtra.state());
        assertEquals(1, maharashtra.ownersCount());
        assertEquals(90.0, maharashtra.weightedAvgPr(), 0.001);
    }

    private void assertReminderInterval(ReminderCadence cadence, int intervalDays) {
        LocalDateTime initialReminder = LocalDateTime.of(2026, 1, 1, 16, 0);
        LocalDateTime beforeDue = initialReminder.plusDays(intervalDays - 1L);
        LocalDateTime due = initialReminder.plusDays(intervalDays);
        LocalDateTime afterDue = due.plusDays(1);
        SolarSite reminderSite = site(SITE_ID, "Reminder site", 10.0);
        reminderSite.setReminderCadence(cadence);
        AlertLog openAlert = new AlertLog(reminderSite, initialReminder.toLocalDate(), "Low PR");
        openAlert.setRecordedAt(initialReminder);
        openAlert.setLastReminderAt(initialReminder);
        openAlert.setLatestPr(60.0);
        openAlert.setLowestPr(60.0);

        SystemSyncState syncState = new SystemSyncState(initialReminder);
        SystemSyncStateRepository syncStateRepository = mock(SystemSyncStateRepository.class);
        when(syncStateRepository.findByIdForUpdate(1L)).thenAnswer(invocation -> Optional.of(syncState));
        when(readingRepository.findLowPerformanceReadingsRecordedBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(alertRepository.findByResolvedFalseOrderByReadingDateAscIdAsc()).thenReturn(List.of(openAlert));

        DashboardSnapshotService snapshots = new DashboardSnapshotService(
                syncStateRepository, readingRepository, alertRepository);
        snapshots.fetchData(beforeDue);
        assertEquals(1, openAlert.getReminderCount());
        assertEquals(initialReminder, openAlert.getLastReminderAt());

        snapshots.fetchData(due);
        assertEquals(2, openAlert.getReminderCount());
        assertEquals(due, openAlert.getLastReminderAt());
        assertTrue(openAlert.getMessage().contains(cadence.getDisplayName() + " Reminder #1"));

        snapshots.fetchData(afterDue);
        assertEquals(2, openAlert.getReminderCount());
        assertEquals(due, openAlert.getLastReminderAt());
    }

    private void givenData(List<DailyReading> readings, List<AlertLog> alerts) {
        when(readingRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateAscReadingTimeAscIdAsc(SITE_ID, OWNER_ID))
                .thenReturn(readings);
        when(alertRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateDesc(SITE_ID, OWNER_ID))
                .thenReturn(alerts);
    }

    private DailyReading reading(LocalDate date, LocalTime time, double energy, double irradiance, double pr) {
        return reading(site, date, time, energy, irradiance, pr);
    }

    private DailyReading reading(
            SolarSite readingSite, LocalDate date, LocalTime time, double energy, double irradiance, double pr) {
        DailyReading reading = new DailyReading();
        reading.setSolarSite(readingSite);
        reading.setReadingDate(date);
        reading.setReadingTime(time);
        reading.setEnergyKwh(energy);
        reading.setIrradiance(irradiance);
        reading.setPerformanceRatio(pr);
        return reading;
    }

    private SolarSite site(Long id, String name, double capacity) {
        SolarSite site = new SolarSite(name, capacity, "Test location");
        site.setId(id);
        return site;
    }

    private SolarSite site(Long id, String name, double capacity, String state, AppUser owner) {
        SolarSite site = site(id, name, capacity);
        site.setState(state);
        site.setOwner(owner);
        return site;
    }
}
