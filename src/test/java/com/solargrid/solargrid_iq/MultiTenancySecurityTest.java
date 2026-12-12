package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.AlertResolvedBy;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.MaintenanceServiceStatus;
import com.solargrid.solargrid_iq.model.ReminderCadence;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.model.SystemSyncState;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.config.StartupDataInitializer;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.SystemSyncStateRepository;
import com.solargrid.solargrid_iq.service.AccountService;
import com.solargrid.solargrid_iq.service.DashboardSnapshotService;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MultiTenancySecurityTest {
    @Autowired
    private MockMvc mockMvc;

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

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AccountService accountService;

    @Autowired
    private SolarMonitoringService monitoringService;

    @Autowired
    private DashboardSnapshotService snapshotService;

    @Autowired
    private StartupDataInitializer startupDataInitializer;

    @Autowired
    private EntityManager entityManager;

    @Value("${APP_ADMIN_USERNAME:admin}")
    private String adminUsername;

    @Value("${APP_ADMIN_PASSWORD:admin123}")
    private String adminPassword;

    @Test
    void rootRedirectsUnauthenticatedVisitorsToLogin() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginRedirectsAdminToAdminDashboard() throws Exception {
        mockMvc.perform(formLogin("/login").user(adminUsername).password(adminPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    @Test
    void loginRedirectsUserToUserDashboard() throws Exception {
        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());

        AppUser demoUser = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite demoSite = siteRepository.findAllByOwner_IdOrderBySiteNameAsc(demoUser.getId()).get(0);
        mockMvc.perform(get("/sites/" + demoSite.getId() + "/edit").session(session))
                .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void dashboardAndAnalysisDefaultToAllOwnedSitesAndKeepControlsInTheirBars() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        createTestSite(owner, "Default portfolio east " + UUID.randomUUID(), 10.0);
        createTestSite(owner, "Default portfolio west " + UUID.randomUUID(), 15.0);

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        String dashboardHtml = mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String dashboardHeader = dashboardHtml.substring(0, dashboardHtml.indexOf("</header>"));
        assertTrue(dashboardHtml.contains("value=\"all\" selected=\"selected\""));
        assertTrue(dashboardHtml.contains("href=\"/analysis?siteId=all\""));
        assertTrue(dashboardHeader.contains(">demo_user</span>"));
        assertTrue(dashboardHeader.contains(">Logout</button>"));
        assertTrue(!dashboardHeader.contains("Showing data up to:"));
        assertTrue(!dashboardHeader.contains("Fetch Data"));
        assertTrue(dashboardHtml.contains("Showing data up to:"));
        assertTrue(dashboardHtml.contains(">Fetch Data</button>"));

        String blankSiteDashboardHtml = mockMvc.perform(get("/dashboard").param("siteId", "").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(blankSiteDashboardHtml.contains("All Sites (Combined)"));

        String analysisHtml = mockMvc.perform(get("/analysis").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String analysisHeader = analysisHtml.substring(0, analysisHtml.indexOf("</header>"));
        assertTrue(analysisHtml.contains("All Sites Portfolio Analysis"));
        assertTrue(analysisHeader.contains(">demo_user</span>"));
        assertTrue(analysisHeader.contains(">Logout</button>"));
        assertTrue(analysisHeader.contains("href=\"/dashboard?siteId=all\""));

        String blankSiteAnalysisHtml = mockMvc.perform(get("/analysis").param("siteId", "").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(blankSiteAnalysisHtml.contains("All Sites Portfolio Analysis"));
    }

    @Test
    @Transactional
    void dashboardShowsDedicatedAlertsAndOwnerScopedSiteManagement() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite firstSite = createTestSite(owner, "Alert panel east " + UUID.randomUUID(), 10.0);
        SolarSite secondSite = createTestSite(owner, "Alert panel west " + UUID.randomUUID(), 15.0);
        AppUser otherOwner = accountService.registerUser(
                "alert_tenant_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password-123");
        SolarSite privateSite = createTestSite(otherOwner, "Private alert site " + UUID.randomUUID(), 20.0);
        LocalDateTime alertTimestamp = snapshotService.getLastSyncCutoff().minusMinutes(1);
        LocalDate alertDate = alertTimestamp.toLocalDate();
        AlertLog ownedAlert = new AlertLog(firstSite, alertDate, "Panel-specific low PR warning");
        ownedAlert.setRecordedAt(alertTimestamp);
        ownedAlert.setLatestPr(68.0);
        ownedAlert.setLowestPr(58.2);
        ownedAlert.setAffectedReadingsCount(14);
        ownedAlert = alertRepository.save(ownedAlert);
        AlertLog privateAlert = new AlertLog(privateSite, alertDate, "Private tenant warning");
        privateAlert.setRecordedAt(alertTimestamp);
        privateAlert = alertRepository.save(privateAlert);
        Long ownedAlertId = ownedAlert.getId();
        Long privateAlertId = privateAlert.getId();

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        String singleSiteHtml = mockMvc.perform(get("/dashboard")
                        .param("siteId", firstSite.getId().toString())
                        .session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(singleSiteHtml.contains("Active Soiling Alerts"));
        assertTrue(singleSiteHtml.contains("Current PR 68.0%"));
        assertTrue(singleSiteHtml.contains("Lowest PR 58.2%"));
        assertTrue(singleSiteHtml.contains("14 low readings"));
        assertTrue(singleSiteHtml.contains("1 reminder sent"));
        assertTrue(singleSiteHtml.contains("Request Maintenance"));
        assertTrue(singleSiteHtml.contains("Mark Resolved"));
        assertTrue(singleSiteHtml.contains("href=\"/sites/" + firstSite.getId() + "/edit\">Edit Site</a>"));
        assertTrue(!singleSiteHtml.contains("Log Daily Generation Reading"));
        assertTrue(!singleSiteHtml.contains("Review and resolve"));
        assertTrue(!singleSiteHtml.contains("<details class=\"alert-actions\""));

        mockMvc.perform(get("/dashboard").param("siteId", secondSite.getId().toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("All Clear")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "No active soiling warnings — all arrays operating above 75% PR target.")));

        String portfolioHtml = mockMvc.perform(get("/dashboard").param("siteId", "all").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(portfolioHtml.contains("Manage Sites"));
        for (SolarSite site : siteRepository.findAllByOwner_IdOrderBySiteNameAsc(owner.getId())) {
            assertTrue(portfolioHtml.contains("href=\"/sites/" + site.getId() + "/edit\""));
        }
        assertTrue(!portfolioHtml.contains("Private alert site"));
        assertTrue(portfolioHtml.contains("name=\"siteId\" value=\"all\""));

        mockMvc.perform(post("/alerts/" + ownedAlertId + "/resolve")
                        .param("siteId", "all")
                        .session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?siteId=all"));
        assertTrue(alertRepository.findById(ownedAlertId).orElseThrow().isResolved());

        mockMvc.perform(post("/alerts/" + privateAlertId + "/resolve")
                        .param("siteId", "all")
                        .session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNotFound());
        assertTrue(!alertRepository.findById(privateAlertId).orElseThrow().isResolved());
    }

    @Test
    @Transactional
    void lowPrReadingsShareOneIncidentAndCleaningAllowsANewIncident() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = createTestSite(owner, "Incident lifecycle " + UUID.randomUUID(), 10.0);
        assertEquals(ReminderCadence.WEEKLY, site.getReminderCadence());
        Long siteId = site.getId();
        LocalDateTime firstCutoff = LocalDateTime.of(2026, 1, 1, 16, 0);
        syncStateRepository.save(new SystemSyncState(firstCutoff.minusMinutes(1)));

        readingRepository.save(recordedReading(
                site, firstCutoff.minusSeconds(30), 58.2));
        readingRepository.save(recordedReading(
                site, firstCutoff.minusSeconds(20), 68.0));
        snapshotService.fetchData(firstCutoff);

        var activeAlerts = alertRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(siteId, owner.getId());
        assertEquals(1, activeAlerts.size());
        Long originalAlertId = activeAlerts.get(0).getId();
        assertEquals(2, activeAlerts.get(0).getAffectedReadingsCount());
        assertEquals(68.0, activeAlerts.get(0).getLatestPr(), 0.001);
        assertEquals(58.2, activeAlerts.get(0).getLowestPr(), 0.001);
        assertEquals(1, activeAlerts.get(0).getReminderCount());

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/sites/" + siteId + "/edit").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Weekly")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Monthly")));
        mockMvc.perform(post("/sites/" + siteId + "/update")
                        .session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("siteName", site.getSiteName())
                        .param("capacityKw", "10.0")
                        .param("location", site.getLocation())
                        .param("state", site.getState())
                        .param("reminderCadence", "MONTHLY"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?siteId=" + siteId));
        assertEquals(ReminderCadence.MONTHLY,
                siteRepository.findByIdAndOwner_Id(siteId, owner.getId()).orElseThrow().getReminderCadence());

        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2 low readings")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Monthly reminders")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Next reminder due")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("1 reminder sent")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"reminderCadence\"")));

        mockMvc.perform(post("/alerts/" + originalAlertId + "/resolve")
                        .param("siteId", siteId.toString())
                        .session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?siteId=" + siteId));
        assertTrue(alertRepository.findById(originalAlertId).orElseThrow().isResolved());

        LocalDateTime nextCutoff = firstCutoff.plusMinutes(2);
        readingRepository.save(recordedReading(site, firstCutoff.plusMinutes(1), 70.0));
        snapshotService.fetchData(nextCutoff);
        activeAlerts = alertRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(siteId, owner.getId());
        assertEquals(1, activeAlerts.size());
        assertEquals(1, activeAlerts.get(0).getAffectedReadingsCount());
        assertEquals(70.0, activeAlerts.get(0).getLatestPr(), 0.001);
        assertEquals(1, activeAlerts.get(0).getReminderCount());

        snapshotService.fetchData(nextCutoff.plusDays(29));
        assertEquals(1, activeAlerts.get(0).getReminderCount());
        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("1 reminder sent")));

        snapshotService.fetchData(nextCutoff.plusDays(30));
        activeAlerts = alertRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(siteId, owner.getId());
        assertEquals(2, activeAlerts.get(0).getReminderCount());
        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2 reminders sent")));

        mockMvc.perform(get("/analysis")
                        .param("siteId", siteId.toString())
                        .param("period", "daily")
                        .param("from", firstCutoff.toLocalDate().toString())
                        .param("to", firstCutoff.toLocalDate().toString())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("3 / 1")));
    }

    @Test
    @Transactional
    void startupMigrationMergesLegacyOpenAlertsForEachSite() {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = createTestSite(owner, "Legacy alert merge " + UUID.randomUUID(), 10.0);
        LocalDate firstDate = LocalDate.of(2025, 3, 10);
        AlertLog first = new AlertLog(site, firstDate, "PR dropped to 55.0% on legacy reading");
        first.setRecordedAt(firstDate.atTime(10, 0));
        AlertLog second = new AlertLog(site, firstDate.plusDays(1), "PR dropped to 62.0% on legacy reading");
        second.setRecordedAt(firstDate.plusDays(1).atTime(10, 0));
        first = alertRepository.save(first);
        second = alertRepository.save(second);
        Long firstAlertId = first.getId();
        Long secondAlertId = second.getId();
        jdbcTemplate.update("UPDATE alert_log SET reminder_count = 0 WHERE id = ?", firstAlertId);
        jdbcTemplate.update("UPDATE alert_log SET reminder_count = NULL WHERE id = ?", secondAlertId);
        entityManager.clear();

        startupDataInitializer.run(new DefaultApplicationArguments());

        var activeAlerts = alertRepository
                .findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(site.getId(), owner.getId());
        assertEquals(1, activeAlerts.size());
        AlertLog merged = activeAlerts.get(0);
        assertEquals(firstAlertId, merged.getId());
        assertEquals(firstDate, merged.getReadingDate());
        assertEquals(2, merged.getAffectedReadingsCount());
        assertEquals(62.0, merged.getLatestPr(), 0.001);
        assertEquals(55.0, merged.getLowestPr(), 0.001);
        assertEquals(2, merged.getReminderCount());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT reminder_count FROM alert_log WHERE id = ?", Integer.class, firstAlertId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT reminder_count FROM alert_log WHERE id = ?", Integer.class, secondAlertId));
        assertTrue(alertRepository.findById(secondAlertId).orElseThrow().isResolved());
    }

    @Test
    void publicPagesRenderAndAdminCanLoadNationalOverview() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/register")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">admin</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));
        SolarSite site = siteRepository.findAll().get(0);
        mockMvc.perform(get("/admin/sites/" + site.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">admin</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));
    }

    @Test
    @Transactional
    void adminStateComparisonAndCsvAreAdminOnlyAndRespectPeriodDates() throws Exception {
        AppUser eastOwner = accountService.registerUser(
                "admin_east_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10),
                "password-123");
        AppUser westOwner = accountService.registerUser(
                "admin_west_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10),
                "password-123");
        SolarSite eastSite = createTestSite(eastOwner, "Admin east " + UUID.randomUUID(), 10.0);
        SolarSite eastSecondSite = createTestSite(eastOwner, "Admin east second " + UUID.randomUUID(), 30.0);
        SolarSite westSite = createTestSite(westOwner, "Admin west " + UUID.randomUUID(), 20.0);
        String comparisonKey = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String eastState = "Karnataka " + comparisonKey;
        String westState = "Maharashtra " + comparisonKey;
        eastSite.setState(eastState);
        eastSecondSite.setState(eastState);
        westSite.setState(westState);
        siteRepository.save(eastSite);
        siteRepository.save(eastSecondSite);
        siteRepository.save(westSite);

        LocalDate reportDate = LocalDate.now();
        monitoringService.recordReading(eastSite.getId(), reportDate, LocalTime.of(9, 0), 25.0, 5.0);
        monitoringService.recordReading(eastSecondSite.getId(), reportDate, LocalTime.of(9, 0), 90.0, 5.0);
        monitoringService.recordReading(westSite.getId(), reportDate, LocalTime.of(9, 0), 90.0, 5.0);
        AlertLog activeAlert = new AlertLog(eastSite, reportDate, "Open soiling incident");
        alertRepository.save(activeAlert);

        mockMvc.perform(get("/admin/dashboard")
                        .param("period", "all")
                        .param("from", reportDate.toString())
                        .param("to", reportDate.toString())
                        .with(user(adminUsername).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("National State Comparison")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("stateEnergyChart")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("statePrChart")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(eastState)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(westState)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View Sites")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("75% operational target")));

        mockMvc.perform(get("/admin/dashboard/export")
                        .param("period", "all")
                        .param("from", reportDate.toString())
                        .param("to", reportDate.toString())
                        .with(user(adminUsername).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"national-state-comparison-all.csv\""))
                .andExpect(header().string("Content-Type", "text/csv; charset=UTF-8"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "State,Owners,Sites,Capacity_kWp,Actual_Energy_kWh,Ideal_Baseline_kWh,"
                                + "Soiling_Loss_kWh,Weighted_Avg_PR_Percent,Active_Alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"" + eastState + "\",1,2,40.00,115.00,200.00,85.00,57.50,1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"" + westState + "\",1,1,20.00,90.00,100.00,10.00,90.00,0")));

        mockMvc.perform(get("/admin/dashboard").with(user("regular").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/dashboard/export").with(user("regular").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/dashboard/export"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Location", "/login"));
    }

    @Test
    @Transactional
    void registrationIgnoresAttemptedAdminRole() throws Exception {
        String username = "test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        mockMvc.perform(post("/register")
                        .param("username", username)
                        .param("password", "password-123")
                        .param("confirmPassword", "password-123")
                        .param("role", "ADMIN")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"));

        AppUser user = userRepository.findByUsernameIgnoreCase(username).orElseThrow();
        assertEquals(UserRole.USER, user.getRole());
        assertTrue(passwordEncoder.matches("password-123", user.getPassword()));
    }

    @Test
    void telemetryIsPublicCsrfExemptAndValidatesSiteId() throws Exception {
        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"siteId":999999999,"energyKwh":10.0,"irradiance":5.0}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @Transactional
    void telemetryStoresReadingTimeAndReportsRenderIt() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = new SolarSite(
                "Telemetry test " + UUID.randomUUID().toString().substring(0, 8), 10.0, "Test location");
        site.setOwner(owner);
        site.setState("Karnataka");
        site = siteRepository.save(site);
        Long siteId = site.getId();

        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"siteId":%d,"energyKwh":42.0,"irradiance":5.0,"readingDate":"2026-12-11","readingTime":"06:00"}
                                """.formatted(siteId)))
                .andExpect(status().isOk());

        LocalTime fallbackStart = LocalTime.now().truncatedTo(ChronoUnit.MINUTES);
        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"siteId":%d,"energyKwh":42.0,"irradiance":5.0,"readingDate":"2026-12-11"}
                                """.formatted(siteId)))
                .andExpect(status().isOk());
        LocalTime fallbackEnd = LocalTime.now().truncatedTo(ChronoUnit.MINUTES);

        LocalTime blankFallbackStart = LocalTime.now().truncatedTo(ChronoUnit.MINUTES);
        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"siteId":%d,"energyKwh":42.0,"irradiance":5.0,"readingDate":"2026-12-11","readingTime":"  "}
                                """.formatted(siteId)))
                .andExpect(status().isOk());
        LocalTime blankFallbackEnd = LocalTime.now().truncatedTo(ChronoUnit.MINUTES);

        var readings = readingRepository.findBySolarSite_IdOrderByReadingDateDescReadingTimeDescIdDesc(siteId)
                .stream()
                .sorted(Comparator.comparing(DailyReading::getId))
                .toList();
        assertEquals(3, readings.size());
        assertEquals(LocalTime.of(6, 0), readings.get(0).getReadingTime());
        assertTrue(readings.get(1).getReadingTime().equals(fallbackStart)
                        || readings.get(1).getReadingTime().equals(fallbackEnd),
                "An omitted readingTime should use the current minute.");
        assertTrue(readings.get(2).getReadingTime().equals(blankFallbackStart)
                        || readings.get(2).getReadingTime().equals(blankFallbackEnd),
                "A blank readingTime should use the current minute.");
        assertTrue(readings.get(1).getRecordedAt() != null);

        DailyReading legacyReading = new DailyReading();
        legacyReading.setSolarSite(site);
        legacyReading.setReadingDate(LocalDate.of(2026, 12, 10));
        legacyReading.setEnergyKwh(42.0);
        legacyReading.setIrradiance(5.0);
        legacyReading.setPerformanceRatio(84.0);
        readingRepository.save(legacyReading);

        snapshotService.fetchData();
        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2026-12-11 06:00")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-dates=\"2026-12-11 06:00|")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<td>06:00</td>")));

        mockMvc.perform(get("/admin/sites/" + siteId).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<td>06:00</td>")));
    }

    @Test
    void usersCannotOpenAdminDashboard() throws Exception {
        mockMvc.perform(get("/admin/dashboard").with(user("regular").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/dashboard/fetch")
                        .with(user("admin").roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void startupBackfillsEverySolarSiteWithOwnerAndState() {
        Long incompleteSiteCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM solar_site WHERE user_id IS NULL OR state IS NULL OR TRIM(state) = ''",
                Long.class);

        assertEquals(0L, incompleteSiteCount);
    }

    @Test
    @Transactional
    void userCannotReadOrWriteAnotherUsersSite() throws Exception {
        String otherUsername = "tenant_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        AppUser otherUser = accountService.registerUser(otherUsername, "password-123");
        SolarSite otherUsersSite = monitoringService.addSiteForOwner(
                otherUser.getId(), "Private site", 10.0, "Test location", "Karnataka");

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/dashboard")
                        .param("siteId", otherUsersSite.getId().toString())
                        .session(session))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/analysis")
                        .param("siteId", otherUsersSite.getId().toString())
                        .session(session))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/analysis/export.csv")
                        .param("siteId", otherUsersSite.getId().toString())
                        .session(session))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/readings/save")
                        .session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("siteId", otherUsersSite.getId().toString())
                        .param("readingDate", "2026-12-11")
                        .param("energyKwh", "12")
                        .param("irradiance", "3"))
                .andExpect(status().isNotFound());
    }

    @Test
    @Transactional
    void analysisPageAndCsvExportUseOwnedSiteData() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = new SolarSite(
                "Analysis test " + UUID.randomUUID().toString().substring(0, 8), 10.0, "Test location");
        site.setOwner(owner);
        site.setState("Karnataka");
        site = siteRepository.save(site);
        Long siteId = site.getId();
        LocalDate date = LocalDate.of(2026, 12, 12);
        monitoringService.recordReading(siteId, date, LocalTime.of(10, 0), 30.0, 5.0);

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/analysis")
                        .param("siteId", siteId.toString())
                        .param("period", "daily")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2026-12-12")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Period Breakdown")));

        mockMvc.perform(get("/analysis/export.csv")
                        .param("siteId", siteId.toString())
                        .param("period", "daily")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Period,Readings Count,Avg Irradiance")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"2026-12-12\",1,5.00,30.00,50.00,60.00")));
    }

    @Test
    @Transactional
    void combinedDashboardAnalysisAndCsvStayWithinTheAuthenticatedOwnersSites() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite firstSite = createTestSite(owner, "Portfolio owned east " + UUID.randomUUID(), 10.0);
        SolarSite secondSite = createTestSite(owner, "Portfolio owned west " + UUID.randomUUID(), 20.0);
        AppUser otherOwner = accountService.registerUser(
                "portfolio_tenant_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password-123");
        SolarSite privateSite = createTestSite(otherOwner, "Private portfolio secret", 100.0);
        LocalDate date = LocalDate.of(2099, 1, 1);
        monitoringService.recordReading(firstSite.getId(), date, LocalTime.of(10, 0), 40.0, 5.0);
        monitoringService.recordReading(secondSite.getId(), date, LocalTime.of(10, 0), 50.0, 5.0);
        monitoringService.recordReading(privateSite.getId(), date, LocalTime.of(10, 0), 99999.0, 5.0);
        snapshotService.fetchData();

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/dashboard").param("siteId", "all").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("All Sites (Combined)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Portfolio owned east")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Portfolio owned west")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-dates=\"2099-01-01 10:00\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-prs=\"60.0\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/analysis?siteId=all\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"siteId\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Private portfolio secret"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("99999.0"))));

        mockMvc.perform(get("/analysis")
                        .param("siteId", "all")
                        .param("period", "daily")
                        .param("from", date.toString())
                        .param("to", date.toString())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("All Sites Portfolio Analysis")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("90.0 kWh")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("150.0 kWh")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("60.0%")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Portfolio owned east")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Portfolio owned west")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Private portfolio secret"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("99999.0"))));

        mockMvc.perform(get("/analysis/export.csv")
                        .param("siteId", "all")
                        .param("period", "daily")
                        .param("from", date.toString())
                        .param("to", date.toString())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("all-sites-daily-analysis.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"2099-01-01\",2,5.00,90.00,150.00,60.00")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("99999.00"))));
    }

    @Test
    @Transactional
    void telemetryIsStoredButHiddenUntilManualSnapshotFetch() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = createTestSite(owner, "Snapshot test " + UUID.randomUUID(), 10.0);
        Long siteId = site.getId();
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(1);
        syncStateRepository.save(new SystemSyncState(cutoff));

        mockMvc.perform(post("/api/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"siteId":%d,"energyKwh":10.0,"irradiance":5.0,"readingDate":"2098-02-03","readingTime":"10:00"}
                                """.formatted(siteId)))
                .andExpect(status().isOk());

        DailyReading ingested = readingRepository
                .findBySolarSite_IdOrderByReadingDateDescReadingTimeDescIdDesc(siteId)
                .get(0);
        assertEquals(10.0, ingested.getEnergyKwh(), 0.001);
        assertTrue(ingested.getRecordedAt().isAfter(cutoff));
        assertEquals(0, alertRepository.findBySolarSite_IdOrderByReadingDateDesc(siteId).size());

        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Showing data up to:")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fetch Data")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("2098-02-03"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("demo_user")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));

        mockMvc.perform(post("/dashboard/fetch")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("siteId", siteId.toString())
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?siteId=" + siteId));

        mockMvc.perform(get("/dashboard").param("siteId", siteId.toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2098-02-03")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("20.0%")));
        assertEquals(1, alertRepository.findBySolarSite_IdOrderByReadingDateDesc(siteId).size());
        assertTrue(snapshotService.getLastSyncCutoff().isAfter(cutoff));
    }

    @Test
    @Transactional
    void authenticatedTemplatesHaveExplicitLogoutAndDashboardHasNoPollingTimers() throws Exception {
        var loginResult = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("demo_user")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));
        mockMvc.perform(get("/analysis").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("demo_user")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));

        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = siteRepository.findAllByOwner_IdOrderBySiteNameAsc(owner.getId()).get(0);
        mockMvc.perform(get("/sites/" + site.getId() + "/edit").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("demo_user")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")));

        String dashboardJs = Files.readString(Path.of("src/main/resources/static/js/dashboard.js"));
        assertTrue(!dashboardJs.contains("setInterval("));
        assertTrue(!dashboardJs.contains("new WebSocket("));
        assertTrue(!dashboardJs.contains("new EventSource("));
    }

    @Test
    @Transactional
    void ownerAndAdminCanProgressMaintenanceTicketAndOwnerCanSelfResolve() throws Exception {
        AppUser owner = userRepository.findByUsernameIgnoreCase("demo_user").orElseThrow();
        SolarSite site = createTestSite(owner, "Maintenance workflow " + UUID.randomUUID(), 18.0);
        LocalDateTime detectedAt = snapshotService.getLastSyncCutoff().minusMinutes(2);
        AlertLog ticket = new AlertLog(site, detectedAt.toLocalDate(), "Low performance warning");
        ticket.setRecordedAt(detectedAt);
        ticket.setLatestPr(68.0);
        ticket.setLowestPr(64.0);
        Long ticketId = alertRepository.save(ticket).getId();

        var userLogin = mockMvc.perform(formLogin("/login").user("demo_user").password("user123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession userSession = (MockHttpSession) userLogin.getRequest().getSession(false);

        mockMvc.perform(post("/alerts/" + ticketId + "/request-maintenance")
                        .session(userSession)
                        .param("siteId", site.getId().toString())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?siteId=" + site.getId()));
        AlertLog requested = alertRepository.findById(ticketId).orElseThrow();
        assertEquals(MaintenanceServiceStatus.PENDING, requested.getServiceStatus());
        assertTrue(requested.getRequestedAt() != null);
        mockMvc.perform(get("/dashboard").param("siteId", site.getId().toString()).session(userSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pending Vendor Review")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Request Maintenance"))));

        mockMvc.perform(get("/admin/dashboard").with(user(adminUsername).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Vendor Maintenance Requests")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(site.getSiteName())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Accept")));

        LocalDateTime ingestionAt = snapshotService.getLastSyncCutoff().plusMinutes(1);
        readingRepository.save(recordedReading(site, ingestionAt, 62.0));
        snapshotService.fetchData(ingestionAt.plusMinutes(1));
        AlertLog updated = alertRepository.findById(ticketId).orElseThrow();
        assertEquals(MaintenanceServiceStatus.PENDING, updated.getServiceStatus());
        assertEquals(2, updated.getAffectedReadingsCount());
        assertEquals(62.0, updated.getLatestPr(), 0.001);
        assertEquals(62.0, updated.getLowestPr(), 0.001);

        mockMvc.perform(post("/admin/alerts/" + ticketId + "/accept")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        AlertLog accepted = alertRepository.findById(ticketId).orElseThrow();
        assertEquals(MaintenanceServiceStatus.ACCEPTED, accepted.getServiceStatus());
        assertTrue(accepted.getAcceptedAt() != null);

        mockMvc.perform(post("/admin/alerts/" + ticketId + "/working")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        AlertLog working = alertRepository.findById(ticketId).orElseThrow();
        assertEquals(MaintenanceServiceStatus.WORKING, working.getServiceStatus());
        assertTrue(working.getWorkingAt() != null);

        mockMvc.perform(post("/admin/alerts/" + ticketId + "/resolve")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        AlertLog resolved = alertRepository.findById(ticketId).orElseThrow();
        assertTrue(resolved.isResolved());
        assertEquals(MaintenanceServiceStatus.RESOLVED, resolved.getServiceStatus());
        assertEquals(AlertResolvedBy.ADMIN, resolved.getResolvedBy());
        assertTrue(resolved.getResolvedAt() != null);

        SolarSite selfResolveSite = createTestSite(owner, "Self resolve " + UUID.randomUUID(), 9.0);
        AlertLog selfResolve = new AlertLog(selfResolveSite, detectedAt.toLocalDate(), "Low PR");
        selfResolve.setRecordedAt(detectedAt);
        Long selfResolveId = alertRepository.save(selfResolve).getId();
        mockMvc.perform(post("/alerts/" + selfResolveId + "/resolve")
                        .session(userSession)
                        .param("siteId", selfResolveSite.getId().toString())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        AlertLog selfResolved = alertRepository.findById(selfResolveId).orElseThrow();
        assertTrue(selfResolved.isResolved());
        assertEquals(MaintenanceServiceStatus.RESOLVED, selfResolved.getServiceStatus());
        assertEquals(AlertResolvedBy.USER, selfResolved.getResolvedBy());
    }

    @Test
    @Transactional
    void disabledUsersCanAuthenticateButOnlyReachRestrictedPageUntilReenabled() throws Exception {
        String username = "disabled_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        AppUser user = accountService.registerUser(username, "password-123");
        SolarSite site = createTestSite(user, "Disabled account site", 12.0);
        Long userId = user.getId();
        Long siteId = site.getId();

        mockMvc.perform(get("/admin/users").with(user(adminUsername).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(username)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Protected")));
        mockMvc.perform(get("/admin/users").with(user("regular").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/users/" + userId + "/toggle-status")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"));
        assertFalse(userRepository.findById(userId).orElseThrow().isEnabled());

        var loginResult = mockMvc.perform(formLogin("/login").user(username).password("password-123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/restricted"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/restricted").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("temporarily suspended")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(username)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Logout</button>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Dashboard</a>"))));
        mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/restricted"));
        mockMvc.perform(get("/analysis").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/restricted"));
        mockMvc.perform(get("/sites/" + siteId + "/edit").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/restricted"));
        mockMvc.perform(get("/analysis/export.csv")
                        .param("siteId", siteId.toString())
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/restricted"));

        mockMvc.perform(post("/admin/users/" + userId + "/toggle-status")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());
        assertTrue(userRepository.findById(userId).orElseThrow().isEnabled());
        mockMvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());
    }

    @Test
    @Transactional
    void adminCanDeleteUserPortfolioAndCannotModifyAdminAccount() throws Exception {
        String username = "delete_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        AppUser user = accountService.registerUser(username, "password-123");
        SolarSite site = createTestSite(user, "Cascade cleanup site", 11.0);
        LocalDate date = LocalDate.of(2026, 12, 10);
        DailyReading reading = new DailyReading();
        reading.setSolarSite(site);
        reading.setReadingDate(date);
        reading.setEnergyKwh(20.0);
        reading.setIrradiance(4.0);
        reading.setPerformanceRatio(45.0);
        readingRepository.save(reading);
        AlertLog alert = new AlertLog(site, date, "Cascade cleanup alert");
        alertRepository.save(alert);
        Long userId = user.getId();
        Long siteId = site.getId();
        Long adminId = userRepository.findByUsernameIgnoreCase(adminUsername).orElseThrow().getId();

        mockMvc.perform(post("/admin/users/" + adminId + "/toggle-status")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/users/" + adminId + "/delete")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/users/" + userId + "/delete")
                        .with(user(adminUsername).roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"));

        assertTrue(userRepository.findById(userId).isEmpty());
        assertTrue(siteRepository.findById(siteId).isEmpty());
        assertTrue(readingRepository.findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(siteId).isEmpty());
        assertTrue(alertRepository.findBySolarSite_IdOrderByReadingDateDesc(siteId).isEmpty());
    }

    private SolarSite createTestSite(AppUser owner, String name, double capacityKw) {
        SolarSite site = new SolarSite(name, capacityKw, "Test location");
        site.setOwner(owner);
        site.setState("Karnataka");
        return siteRepository.save(site);
    }

    private DailyReading recordedReading(SolarSite site, LocalDateTime recordedAt, double performanceRatio) {
        DailyReading reading = new DailyReading();
        reading.setSolarSite(site);
        reading.setReadingDate(recordedAt.toLocalDate());
        reading.setReadingTime(recordedAt.toLocalTime());
        reading.setRecordedAt(recordedAt);
        reading.setIrradiance(5.0);
        reading.setEnergyKwh(site.getCapacityKw() * 5.0 * performanceRatio / 100.0);
        reading.setPerformanceRatio(performanceRatio);
        return reading;
    }
}
