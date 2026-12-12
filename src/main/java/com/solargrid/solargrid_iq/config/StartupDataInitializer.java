package com.solargrid.solargrid_iq.config;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class StartupDataInitializer implements ApplicationRunner {
    private static final Pattern PR_IN_MESSAGE =
            Pattern.compile("PR(?: dropped to| at)\\s+([0-9]+(?:\\.[0-9]+)?)%");
    private final AppUserRepository userRepository;
    private final SolarSiteRepository siteRepository;
    private final AlertLogRepository alertRepository;
    private final SolarMonitoringService monitoringService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final String adminUsername;
    private final String adminPassword;

    public StartupDataInitializer(
            AppUserRepository userRepository,
            SolarSiteRepository siteRepository,
            AlertLogRepository alertRepository,
            SolarMonitoringService monitoringService,
            PasswordEncoder passwordEncoder,
            JdbcTemplate jdbcTemplate,
            @Value("${APP_ADMIN_USERNAME:admin}") String adminUsername,
            @Value("${APP_ADMIN_PASSWORD:admin123}") String adminPassword) {
        this.userRepository = userRepository;
        this.siteRepository = siteRepository;
        this.alertRepository = alertRepository;
        this.monitoringService = monitoringService;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        AppUser admin = ensureAccount(adminUsername, adminPassword, UserRole.ADMIN);
        AppUser demoUser = ensureAccount("demo_user", "user123", UserRole.USER);
        if (admin.getUsername().equalsIgnoreCase(demoUser.getUsername())) {
            throw new IllegalStateException("Admin and demo account usernames must be different.");
        }

        backfillExistingSites(demoUser);
        enforceSiteOwnershipConstraints();
        backfillReminderCadences();
        migrateLegacyAlertFields();
        migrateServiceStatuses();
        deduplicateOpenAlerts();

        if (siteRepository.count() == 0) {
            seedDemoSite(demoUser);
        }
    }

    private AppUser ensureAccount(String username, String password, UserRole role) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException("Seed account username and password must not be blank.");
        }
        return userRepository.findByUsernameIgnoreCase(username)
                .map(existing -> {
                    if (existing.getRole() != role) {
                        throw new IllegalStateException(
                                "Configured seed username '" + username + "' already belongs to a different role.");
                    }
                    return existing;
                })
                .orElseGet(() -> userRepository.save(
                        new AppUser(username.trim(), passwordEncoder.encode(password), role)));
    }

    private void backfillExistingSites(AppUser demoUser) {
        jdbcTemplate.update("UPDATE solar_site SET user_id = ? WHERE user_id IS NULL", demoUser.getId());
        jdbcTemplate.update(
                "UPDATE solar_site SET state = ? WHERE state IS NULL OR TRIM(state) = ''",
                "Telangana");
    }

    private void enforceSiteOwnershipConstraints() {
        Long unownedSites = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM solar_site WHERE user_id IS NULL OR state IS NULL OR TRIM(state) = ''",
                Long.class);
        if (unownedSites == null || unownedSites != 0) {
            throw new IllegalStateException("Could not backfill ownership and state for every solar site.");
        }
        if (isNullable("user_id")) {
            jdbcTemplate.execute("ALTER TABLE solar_site MODIFY COLUMN user_id BIGINT NOT NULL");
        }
        if (isNullable("state")) {
            jdbcTemplate.execute("ALTER TABLE solar_site MODIFY COLUMN state VARCHAR(255) NOT NULL");
        }
    }

    private void backfillReminderCadences() {
        jdbcTemplate.update(
                "UPDATE solar_site SET reminder_cadence = 'WEEKLY' "
                        + "WHERE reminder_cadence IS NULL OR TRIM(reminder_cadence) = ''");
        if (isNullable("reminder_cadence")) {
            jdbcTemplate.execute(
                    "ALTER TABLE solar_site MODIFY COLUMN reminder_cadence "
                            + "VARCHAR(20) NOT NULL DEFAULT 'WEEKLY'");
        }
    }

    private void migrateLegacyAlertFields() {
        jdbcTemplate.update(
                "UPDATE alert_log SET affected_readings_count = 1 WHERE affected_readings_count IS NULL");
        jdbcTemplate.update(
                "UPDATE alert_log SET reminder_count = 1 "
                        + "WHERE resolved = false AND (reminder_count IS NULL OR reminder_count < 1)");
        jdbcTemplate.update(
                "UPDATE alert_log SET last_reminder_at = COALESCE(recorded_at, TIMESTAMP(reading_date)) "
                        + "WHERE last_reminder_at IS NULL AND (recorded_at IS NOT NULL OR reading_date IS NOT NULL)");
    }

    private void migrateServiceStatuses() {
        jdbcTemplate.update(
                "UPDATE alert_log SET service_status = CASE "
                        + "WHEN resolved = true THEN 'RESOLVED' ELSE 'OPEN' END "
                        + "WHERE service_status IS NULL OR TRIM(service_status) = ''");
        jdbcTemplate.update(
                "UPDATE alert_log SET service_status = 'RESOLVED' "
                        + "WHERE resolved = true AND service_status <> 'RESOLVED'");
        jdbcTemplate.update(
                "UPDATE alert_log SET resolved_at = COALESCE(recorded_at, TIMESTAMP(reading_date)) "
                        + "WHERE resolved = true AND resolved_at IS NULL "
                        + "AND (recorded_at IS NOT NULL OR reading_date IS NOT NULL)");
    }

    private void deduplicateOpenAlerts() {
        Map<Long, List<AlertLog>> alertsBySite = new LinkedHashMap<>();
        for (AlertLog alert : alertRepository.findByResolvedFalseOrderByReadingDateAscIdAsc()) {
            if (alert.getSolarSite() != null && alert.getSolarSite().getId() != null) {
                alertsBySite.computeIfAbsent(alert.getSolarSite().getId(), ignored -> new ArrayList<>()).add(alert);
            }
        }

        for (List<AlertLog> alerts : alertsBySite.values()) {
            AlertLog canonical = alerts.stream()
                    .min(Comparator.comparing(
                            AlertLog::getReadingDate,
                            Comparator.nullsLast(Comparator.naturalOrder())))
                    .orElseThrow();
            LocalDate earliestDate = alerts.stream()
                    .map(AlertLog::getReadingDate)
                    .filter(date -> date != null)
                    .min(LocalDate::compareTo)
                    .orElse(canonical.getReadingDate());

            int affectedReadings = 0;
            int reminderCount = 0;
            Double lowestPr = null;
            Double latestPr = null;
            LocalDateTime latestReadingAt = null;
            LocalDateTime lastReminderAt = null;
            for (AlertLog alert : alerts) {
                affectedReadings += alert.getAffectedReadingsCount();
                reminderCount += alert.getReminderCount();
                Double parsedPr = parsePr(alert.getMessage());
                Double alertLow = alert.getLowestPr() == null ? parsedPr : alert.getLowestPr();
                Double alertLatest = alert.getLatestPr() == null ? parsedPr : alert.getLatestPr();
                if (alertLow != null && (lowestPr == null || alertLow < lowestPr)) {
                    lowestPr = alertLow;
                }

                LocalDateTime observedAt = alert.getRecordedAt() != null
                        ? alert.getRecordedAt()
                        : alert.getReadingDate() == null ? null : alert.getReadingDate().atStartOfDay();
                if (alertLatest != null
                        && (latestReadingAt == null || (observedAt != null && observedAt.isAfter(latestReadingAt)))) {
                    latestPr = alertLatest;
                    latestReadingAt = observedAt;
                }
                if (alert.getLastReminderAt() != null
                        && (lastReminderAt == null || alert.getLastReminderAt().isAfter(lastReminderAt))) {
                    lastReminderAt = alert.getLastReminderAt();
                }
            }

            canonical.setReadingDate(earliestDate);
            canonical.setAffectedReadingsCount(affectedReadings);
            canonical.setReminderCount(reminderCount);
            canonical.setLowestPr(lowestPr);
            canonical.setLatestPr(latestPr);
            if (lastReminderAt == null) {
                lastReminderAt = canonical.getRecordedAt();
                if (lastReminderAt == null && earliestDate != null) {
                    lastReminderAt = earliestDate.atStartOfDay();
                }
            }
            canonical.setLastReminderAt(lastReminderAt);
            canonical.setMessage(mergedAlertMessage(canonical));
            alertRepository.save(canonical);

            for (AlertLog duplicate : alerts) {
                if (duplicate.getId().equals(canonical.getId())) {
                    continue;
                }
                duplicate.setResolved(true);
                duplicate.setServiceStatus(com.solargrid.solargrid_iq.model.MaintenanceServiceStatus.RESOLVED);
                if (duplicate.getResolvedAt() == null) {
                    LocalDateTime duplicateClosedAt = duplicate.getRecordedAt() != null
                            ? duplicate.getRecordedAt()
                            : duplicate.getReadingDate() == null
                                    ? null
                                    : duplicate.getReadingDate().atStartOfDay();
                    duplicate.setResolvedAt(duplicateClosedAt);
                }
                duplicate.setMessage((duplicate.getMessage() == null ? "" : duplicate.getMessage())
                        + " (merged into active alert #" + canonical.getId() + " during startup migration)");
                alertRepository.save(duplicate);
            }
        }
    }

    private Double parsePr(String message) {
        if (message == null) {
            return null;
        }
        Matcher matcher = PR_IN_MESSAGE.matcher(message);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Double.valueOf(matcher.group(1));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String mergedAlertMessage(AlertLog alert) {
        if (alert.getLatestPr() == null || alert.getLowestPr() == null) {
            return alert.getMessage() == null ? "Soiling incident remains open." : alert.getMessage();
        }
        String firstDetected = alert.getReadingDate() == null ? "an unknown date" : alert.getReadingDate().toString();
        return String.format(
                Locale.ROOT,
                "PR at %.1f%% (lowest %.1f%% across %d readings since %s) — schedule panel cleaning.",
                alert.getLatestPr(),
                alert.getLowestPr(),
                alert.getAffectedReadingsCount(),
                firstDetected);
    }

    private boolean isNullable(String columnName) {
        String nullable = jdbcTemplate.queryForObject(
                """
                        SELECT IS_NULLABLE
                        FROM information_schema.COLUMNS
                        WHERE TABLE_SCHEMA = DATABASE()
                          AND TABLE_NAME = 'solar_site'
                          AND COLUMN_NAME = ?
                        """,
                String.class,
                columnName);
        return "YES".equalsIgnoreCase(nullable);
    }

    private void seedDemoSite(AppUser demoUser) {
        SolarSite site = new SolarSite("Main Academic Block Rooftop", 50.0, "Hyderabad Campus");
        site.setOwner(demoUser);
        site.setState("Telangana");
        site = siteRepository.save(site);

        monitoringService.recordReading(site.getId(), LocalDate.now().minusDays(5), 205.0, 5.0);
        monitoringService.recordReading(site.getId(), LocalDate.now().minusDays(4), 198.0, 4.9);
        monitoringService.recordReading(site.getId(), LocalDate.now().minusDays(3), 196.8, 4.8);
        monitoringService.recordReading(site.getId(), LocalDate.now().minusDays(2), 188.0, 5.2);
        monitoringService.recordReading(site.getId(), LocalDate.now().minusDays(1), 178.5, 5.0);
    }
}
