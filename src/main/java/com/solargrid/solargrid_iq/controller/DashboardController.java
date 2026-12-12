package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.ReminderCadence;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.dto.AnalysisReport;
import com.solargrid.solargrid_iq.dto.AnalysisTimeframe;
import com.solargrid.solargrid_iq.dto.PortfolioAnalysis;
import com.solargrid.solargrid_iq.dto.PortfolioDashboard;
import com.solargrid.solargrid_iq.security.AppUserPrincipal;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import com.solargrid.solargrid_iq.service.DashboardSnapshotService;
import com.solargrid.solargrid_iq.util.IndianStates;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ContentDisposition;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.format.annotation.DateTimeFormat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class DashboardController {
    private static final DateTimeFormatter READING_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter SNAPSHOT_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm (dd-MM-yyyy)");
    private final SolarMonitoringService monitoringService;
    private final DashboardSnapshotService snapshotService;

    public DashboardController(SolarMonitoringService monitoringService, DashboardSnapshotService snapshotService) {
        this.monitoringService = monitoringService;
        this.snapshotService = snapshotService;
    }

    @GetMapping("/")
    public String root(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUserPrincipal)) {
            return "redirect:/login";
        }
        return AuthorityUtils.authorityListToSet(authentication.getAuthorities()).contains("ROLE_ADMIN")
                ? "redirect:/admin/dashboard"
                : "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(required = false) String siteId,
            Model model) {
        List<SolarSite> sites = monitoringService.getSitesForOwner(principal.getId());
        boolean hasSiteId = siteId != null && !siteId.isBlank();
        boolean allSitesMode = "all".equalsIgnoreCase(siteId)
                || (!hasSiteId && sites.size() >= 2);
        LocalDateTime lastSyncCutoff = snapshotService.getLastSyncCutoff();
        SolarSite selectedSite;
        if (allSitesMode) {
            selectedSite = null;
        } else if (hasSiteId) {
            selectedSite = findOwnedSite(principal.getId(), siteId);
        } else if (!sites.isEmpty()) {
            selectedSite = sites.get(0);
        } else {
            selectedSite = null;
        }

        List<DailyReading> newestFirst;
        List<AlertLog> alerts;
        double latestPr;
        LocalDate latestReadingDate;
        double latestDayEnergy;
        List<String> chartDates;
        List<Double> chartPrs;
        if (allSitesMode) {
            PortfolioDashboard portfolio = monitoringService.getPortfolioDashboardForOwner(
                    principal.getId(), lastSyncCutoff);
            newestFirst = portfolio.readings();
            alerts = portfolio.activeAlerts();
            latestPr = portfolio.latestDayPerformanceRatio();
            latestReadingDate = portfolio.latestReadingDate();
            latestDayEnergy = portfolio.latestDayEnergyKwh();
            chartDates = portfolio.chartDates();
            chartPrs = portfolio.chartPerformanceRatios();
        } else {
            List<DailyReading> chronological = selectedSite == null
                    ? List.of()
                    : monitoringService.getReadingsForOwner(
                            principal.getId(), selectedSite.getId(), true, lastSyncCutoff);
            newestFirst = selectedSite == null
                    ? List.of()
                    : monitoringService.getReadingsForOwner(
                            principal.getId(), selectedSite.getId(), false, lastSyncCutoff);
            alerts = selectedSite == null
                    ? List.of()
                    : monitoringService.getActiveAlertsForOwner(
                            principal.getId(), selectedSite.getId(), lastSyncCutoff);
            latestPr = newestFirst.isEmpty() ? 0.0 : newestFirst.get(0).getPerformanceRatio();
            latestReadingDate = newestFirst.isEmpty() ? null : newestFirst.get(0).getReadingDate();
            List<DailyReading> latestDayReadings = latestReadingDate == null
                    ? List.of()
                    : chronological.stream()
                            .filter(reading -> latestReadingDate.equals(reading.getReadingDate()))
                            .toList();
            latestDayEnergy = latestDayReadings.stream().mapToDouble(DailyReading::getEnergyKwh).sum();
            chartDates = latestDayReadings.stream()
                    .map(reading -> reading.getReadingDate()
                            + (reading.getReadingTime() == null
                                    ? ""
                                    : " " + reading.getReadingTime().format(READING_TIME_FORMATTER)))
                    .toList();
            chartPrs = latestDayReadings.stream().map(DailyReading::getPerformanceRatio).toList();
        }

        model.addAttribute("sites", sites);
        model.addAttribute("username", principal.getUsername());
        model.addAttribute("selectedSite", selectedSite);
        model.addAttribute("siteScope", allSitesMode ? "all" : selectedSite == null ? "" : selectedSite.getId().toString());
        model.addAttribute("siteIdParam", allSitesMode ? "all" : selectedSite == null ? null : selectedSite.getId());
        model.addAttribute("allSitesMode", allSitesMode);
        model.addAttribute("showPortfolioOption", sites.size() >= 2);
        model.addAttribute("lastSyncCutoff", lastSyncCutoff);
        model.addAttribute("lastSyncCutoffDisplay", lastSyncCutoff.format(SNAPSHOT_FORMATTER));
        model.addAttribute("readings", newestFirst);
        model.addAttribute("alerts", alerts);
        model.addAttribute("latestPr", latestPr);
        model.addAttribute("latestDayEnergy", Math.round(latestDayEnergy * 10.0) / 10.0);
        model.addAttribute("latestReadingDate", latestReadingDate);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("states", IndianStates.ALL);
        model.addAttribute("reminderCadences", ReminderCadence.values());
        model.addAttribute("chartDates", chartDates);
        model.addAttribute("chartPrs", chartPrs);
        return "dashboard";
    }

    @PostMapping("/dashboard/fetch")
    public String fetchDashboardData(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(required = false) String siteId) {
        Long ownedSiteId = null;
        if (siteId != null && !siteId.isBlank() && !"all".equalsIgnoreCase(siteId)) {
            ownedSiteId = findOwnedSite(principal.getId(), siteId).getId();
        }
        snapshotService.fetchData();
        if ("all".equalsIgnoreCase(siteId)) {
            return "redirect:/dashboard?siteId=all";
        }
        if (ownedSiteId != null) {
            return "redirect:/dashboard?siteId=" + ownedSiteId;
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/analysis")
    public String analysis(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(required = false) String siteId,
            @RequestParam(defaultValue = "monthly") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Model model) {
        validateDateRange(from, to);
        AnalysisTimeframe timeframe = AnalysisTimeframe.fromParameter(period);
        List<SolarSite> sites = monitoringService.getSitesForOwner(principal.getId());
        boolean hasSiteId = siteId != null && !siteId.isBlank();
        boolean allSitesMode = "all".equalsIgnoreCase(siteId)
                || (!hasSiteId && sites.size() >= 2);
        SolarSite selectedSite = allSitesMode
                ? null
                : hasSiteId ? findOwnedSite(principal.getId(), siteId) : sites.stream().findFirst().orElse(null);
        PortfolioAnalysis portfolio = allSitesMode
                ? monitoringService.getPortfolioAnalysisForOwner(principal.getId(), timeframe, from, to)
                : null;
        AnalysisReport report = allSitesMode
                ? portfolio.report()
                : selectedSite == null
                        ? AnalysisReport.empty()
                        : monitoringService.getAnalysisForOwner(
                                principal.getId(), selectedSite.getId(), timeframe, from, to)
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        model.addAttribute("sites", sites);
        model.addAttribute("username", principal.getUsername());
        model.addAttribute("selectedSite", selectedSite);
        model.addAttribute("siteScope", allSitesMode ? "all" : selectedSite == null ? "" : selectedSite.getId().toString());
        model.addAttribute("siteIdParam", allSitesMode ? "all" : selectedSite == null ? null : selectedSite.getId());
        model.addAttribute("allSitesMode", allSitesMode);
        model.addAttribute("showPortfolioOption", sites.size() >= 2);
        model.addAttribute("portfolio", portfolio);
        model.addAttribute("report", report);
        model.addAttribute("period", timeframe.parameterValue());
        model.addAttribute("periods", AnalysisTimeframe.values());
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("chartLabels", report.periods().stream().map(row -> row.label()).toList());
        model.addAttribute("chartActual", report.periods().stream()
                .map(row -> row.actualEnergyKwh()).toList());
        model.addAttribute("chartExpected", report.periods().stream()
                .map(row -> row.expectedEnergyKwh()).toList());
        model.addAttribute("chartPrs", report.periods().stream()
                .map(row -> row.averagePerformanceRatio()).toList());
        return "analysis";
    }

    @GetMapping(value = "/analysis/export.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportAnalysis(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String siteId,
            @RequestParam(defaultValue = "monthly") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        validateDateRange(from, to);
        AnalysisTimeframe timeframe = AnalysisTimeframe.fromParameter(period);
        boolean allSitesMode = "all".equalsIgnoreCase(siteId);
        AnalysisReport report;
        String filename;
        if (allSitesMode) {
            PortfolioAnalysis portfolio = monitoringService.getPortfolioAnalysisForOwner(
                    principal.getId(), timeframe, from, to);
            report = portfolio.report();
            filename = "all-sites-" + timeframe.parameterValue() + "-analysis.csv";
        } else {
            SolarSite ownedSite = findOwnedSite(principal.getId(), siteId);
            report = monitoringService.getAnalysisForOwner(
                            principal.getId(), ownedSite.getId(), timeframe, from, to)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            filename = "solargrid-analysis-site-" + ownedSite.getId() + "-" + timeframe.parameterValue() + ".csv";
        }
        String csv = createAnalysisCsv(report);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private SolarSite findOwnedSite(Long ownerId, String siteId) {
        try {
            Long parsedId = Long.valueOf(siteId);
            return monitoringService.getSiteForOwner(ownerId, parsedId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must not be after end date.");
        }
    }

    private String createAnalysisCsv(AnalysisReport report) {
        String header = "Period,Readings Count,Avg Irradiance (kWh/m2),Actual Energy (kWh),"
                + "Expected Clean Energy (kWh),Avg PR (%),Min PR (%),Max PR (%),"
                + "Low-PR Days,Soiling Alerts,Resolved Cleanings";
        String rows = report.periods().stream()
                .map(row -> String.join(",",
                        csvValue(row.label()),
                        Long.toString(row.readingCount()),
                        csvValue(row.averageIrradiance()),
                        csvValue(row.actualEnergyKwh()),
                        csvValue(row.expectedEnergyKwh()),
                        csvValue(row.averagePerformanceRatio()),
                        csvValue(row.minimumPerformanceRatio()),
                        csvValue(row.maximumPerformanceRatio()),
                        Long.toString(row.lowPrDays()),
                        Long.toString(row.alertCount()),
                        Long.toString(row.resolvedAlertCount())))
                .collect(Collectors.joining("\r\n"));
        return header + "\r\n" + rows + "\r\n";
    }

    private String csvValue(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private String csvValue(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    @PostMapping("/readings/save")
    public String saveReading(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam Long siteId,
            @RequestParam LocalDate readingDate,
            @RequestParam double energyKwh,
            @RequestParam double irradiance) {
        monitoringService.recordReadingForOwner(principal.getId(), siteId, readingDate, energyKwh, irradiance)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return "redirect:/dashboard?siteId=" + siteId;
    }

    @PostMapping("/sites/save")
    public String saveSite(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam String siteName,
            @RequestParam double capacityKw,
            @RequestParam String location,
            @RequestParam String state,
            @RequestParam(defaultValue = "WEEKLY") ReminderCadence reminderCadence) {
        SolarSite site = monitoringService.addSiteForOwner(
                principal.getId(), siteName, capacityKw, location, state, reminderCadence);
        return "redirect:/dashboard?siteId=" + site.getId();
    }

    @GetMapping("/sites/{id}/edit")
    public String editSite(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            Model model) {
        SolarSite site = monitoringService.getSiteForOwner(principal.getId(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("site", site);
        model.addAttribute("states", IndianStates.ALL);
        model.addAttribute("reminderCadences", ReminderCadence.values());
        model.addAttribute("username", principal.getUsername());
        return "edit-site";
    }

    @PostMapping("/sites/{id}/update")
    public String updateSite(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam String siteName,
            @RequestParam double capacityKw,
            @RequestParam String location,
            @RequestParam String state,
            @RequestParam(defaultValue = "WEEKLY") ReminderCadence reminderCadence) {
        monitoringService.updateSiteForOwner(
                        principal.getId(), id, siteName, capacityKw, location, state, reminderCadence)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return "redirect:/dashboard?siteId=" + id;
    }

    @PostMapping("/alerts/{id}/resolve")
    public String resolveAlert(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam(required = false) String siteId) {
        String redirectUrl;
        if ("all".equalsIgnoreCase(siteId)) {
            redirectUrl = "redirect:/dashboard?siteId=all";
        } else if (siteId == null || siteId.isBlank()) {
            redirectUrl = "redirect:/dashboard";
        } else {
            SolarSite ownedSite = findOwnedSite(principal.getId(), siteId);
            redirectUrl = "redirect:/dashboard?siteId=" + ownedSite.getId();
        }

        monitoringService.resolveAlertForOwner(principal.getId(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return redirectUrl;
    }

    @PostMapping("/alerts/{id}/request-maintenance")
    public String requestMaintenance(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam(required = false) String siteId) {
        String redirectUrl;
        if ("all".equalsIgnoreCase(siteId)) {
            redirectUrl = "redirect:/dashboard?siteId=all";
        } else if (siteId == null || siteId.isBlank()) {
            redirectUrl = "redirect:/dashboard";
        } else {
            SolarSite ownedSite = findOwnedSite(principal.getId(), siteId);
            redirectUrl = "redirect:/dashboard?siteId=" + ownedSite.getId();
        }
        monitoringService.requestMaintenanceForOwner(principal.getId(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return redirectUrl;
    }

    @PostMapping("/api/telemetry")
    @ResponseBody
    public ResponseEntity<?> receiveTelemetry(@RequestBody TelemetryRequest payload) {
        if (payload.siteId() == null
                || payload.energyKwh() == null
                || payload.irradiance() == null
                || payload.energyKwh() < 0
                || payload.irradiance() < 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "A valid site, energy, and irradiance are required."));
        }
        if (monitoringService.getSiteForTelemetry(payload.siteId()).isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        LocalDate readingDate = payload.readingDate() == null ? LocalDate.now() : payload.readingDate();
        LocalTime readingTime = parseReadingTime(payload.readingTime());
        monitoringService.recordReading(
                payload.siteId(), readingDate, readingTime, payload.energyKwh(), payload.irradiance());
        return ResponseEntity.ok(Map.of("message", "Telemetry recorded"));
    }

    private LocalTime parseReadingTime(String value) {
        if (value == null || value.isBlank()) {
            return LocalTime.now().truncatedTo(ChronoUnit.MINUTES);
        }
        try {
            return LocalTime.parse(value.trim(), READING_TIME_FORMATTER);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Reading time must use HH:mm format.", exception);
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalidFormValue(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(exception.getMessage());
    }

    public record TelemetryRequest(
            Long siteId, Double energyKwh, Double irradiance, LocalDate readingDate, String readingTime) {
    }
}
