package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.ReminderCadence;
import com.solargrid.solargrid_iq.model.SystemSyncState;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SystemSyncStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

@Service
public class DashboardSnapshotService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DashboardSnapshotService.class);
    private static final ZoneId SYNC_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter ALERT_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final SystemSyncStateRepository syncStateRepository;
    private final DailyReadingRepository readingRepository;
    private final AlertLogRepository alertRepository;

    public DashboardSnapshotService(
            SystemSyncStateRepository syncStateRepository,
            DailyReadingRepository readingRepository,
            AlertLogRepository alertRepository) {
        this.syncStateRepository = syncStateRepository;
        this.readingRepository = readingRepository;
        this.alertRepository = alertRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void initializeCheckpoint() {
        syncStateRepository.findById(1L).orElseGet(
                () -> syncStateRepository.save(new SystemSyncState(LocalDateTime.now(SYNC_ZONE))));
    }

    @Transactional(readOnly = true)
    public LocalDateTime getLastSyncCutoff() {
        return syncStateRepository.findById(1L)
                .map(SystemSyncState::getLastSyncCutoff)
                .orElseThrow(() -> new IllegalStateException("Dashboard snapshot checkpoint was not initialized."));
    }

    @Transactional
    public LocalDateTime fetchData() {
        return fetchData(LocalDateTime.now(SYNC_ZONE));
    }

    @Transactional
    public LocalDateTime fetchData(LocalDateTime requestedCutoff) {
        if (requestedCutoff == null) {
            throw new IllegalArgumentException("Snapshot cutoff must not be null.");
        }
        SystemSyncState state = syncStateRepository.findByIdForUpdate(1L)
                .orElseThrow(() -> new IllegalStateException("Dashboard snapshot checkpoint was not initialized."));
        LocalDateTime previousCutoff = state.getLastSyncCutoff();
        LocalDateTime cutoff = requestedCutoff.isBefore(previousCutoff) ? previousCutoff : requestedCutoff;

        for (DailyReading reading : readingRepository
                .findLowPerformanceReadingsRecordedBetween(previousCutoff, cutoff)) {
            Optional<AlertLog> existingAlert = alertRepository
                    .findFirstBySolarSite_IdAndResolvedFalseOrderByReadingDateAscIdAsc(
                            reading.getSolarSite().getId());
            AlertLog alert;
            if (existingAlert.isPresent()) {
                alert = existingAlert.get();
                alert.setAffectedReadingsCount(alert.getAffectedReadingsCount() + 1);
                alert.setLatestPr(reading.getPerformanceRatio());
                alert.setLowestPr(alert.getLowestPr() == null
                        ? reading.getPerformanceRatio()
                        : Math.min(alert.getLowestPr(), reading.getPerformanceRatio()));
                if (reading.getReadingDate() != null
                        && (alert.getReadingDate() == null
                                || reading.getReadingDate().isBefore(alert.getReadingDate()))) {
                    alert.setReadingDate(reading.getReadingDate());
                }
            } else {
                alert = newAlertFor(reading, cutoff);
            }
            alert.setMessage(summaryMessage(alert));
            alertRepository.save(alert);
        }

        evaluateReminders(cutoff);
        state.setLastSyncCutoff(cutoff);
        syncStateRepository.save(state);
        LOGGER.info("Dashboard snapshot advanced to {}", cutoff);
        return cutoff;
    }

    private AlertLog newAlertFor(DailyReading reading, LocalDateTime cutoff) {
        AlertLog alert = new AlertLog(reading.getSolarSite(), reading.getReadingDate(), null);
        alert.setRecordedAt(cutoff);
        alert.setLatestPr(reading.getPerformanceRatio());
        alert.setLowestPr(reading.getPerformanceRatio());
        alert.setAffectedReadingsCount(1);
        alert.setLastReminderAt(cutoff);
        alert.setReminderCount(1);
        return alert;
    }

    private void evaluateReminders(LocalDateTime cutoff) {
        for (AlertLog alert : alertRepository.findByResolvedFalseOrderByReadingDateAscIdAsc()) {
            LocalDateTime lastReminderAt = alert.getLastReminderAt();
            boolean initializedReminderTimestamp = false;
            if (lastReminderAt == null) {
                lastReminderAt = alert.getRecordedAt();
                if (lastReminderAt == null && alert.getReadingDate() != null) {
                    lastReminderAt = alert.getReadingDate().atStartOfDay();
                }
                if (lastReminderAt == null) {
                    lastReminderAt = cutoff;
                }
                alert.setLastReminderAt(lastReminderAt);
                initializedReminderTimestamp = true;
            }

            ReminderCadence cadence = alert.getSolarSite().getReminderCadence();
            LocalDateTime dueAt = lastReminderAt.plusDays(cadence.getIntervalDays());
            if (!cutoff.isBefore(dueAt)) {
                alert.setReminderCount(alert.getReminderCount() + 1);
                alert.setLastReminderAt(cutoff);
                alert.setMessage(summaryMessage(alert));
                alertRepository.save(alert);
            } else if (initializedReminderTimestamp) {
                alert.setMessage(summaryMessage(alert));
                alertRepository.save(alert);
            }
        }
    }

    private String summaryMessage(AlertLog alert) {
        int followUpReminderCount = alert.getReminderCount() - 1;
        String reminderPrefix = followUpReminderCount <= 0
                ? ""
                : alert.getSolarSite().getReminderCadence().getDisplayName()
                        + " Reminder #" + followUpReminderCount + ": ";
        if (alert.getLatestPr() == null || alert.getLowestPr() == null) {
            String existingMessage = alert.getMessage() == null ? "Soiling incident remains open." : alert.getMessage();
            return reminderPrefix + existingMessage;
        }

        String firstDetected = alert.getReadingDate() == null
                ? "an unknown date"
                : alert.getReadingDate().format(ALERT_DATE_FORMATTER);
        return String.format(
                Locale.ROOT,
                "%sPR at %.1f%% (lowest %.1f%% across %d readings since %s) — schedule panel cleaning.",
                reminderPrefix,
                alert.getLatestPr(),
                alert.getLowestPr(),
                alert.getAffectedReadingsCount(),
                firstDetected);
    }
}
