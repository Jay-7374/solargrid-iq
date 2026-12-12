package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.dto.AdminDashboardData;
import com.solargrid.solargrid_iq.dto.AdminComparisonPeriod;
import com.solargrid.solargrid_iq.dto.AdminStateComparisonReport;
import com.solargrid.solargrid_iq.dto.StateComparisonRow;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;

@Controller
public class AdminController {
    private static final String CSV_CONTENT_TYPE = "text/csv; charset=UTF-8";
    private final SolarMonitoringService monitoringService;

    public AdminController(SolarMonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping("/admin/dashboard")
    public String dashboard(
            @RequestParam(required = false) String state,
            @RequestParam(defaultValue = "all") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Authentication authentication,
            Model model) {
        AdminComparisonPeriod selectedPeriod = AdminComparisonPeriod.fromParameter(period);
        AdminStateComparisonReport comparison = monitoringService.getAdminStateComparison(selectedPeriod, from, to);
        AdminDashboardData dashboard = state == null || state.isBlank()
                ? null
                : monitoringService.getAdminDashboard(state);
        model.addAttribute("dashboard", dashboard);
        model.addAttribute("comparison", comparison);
        model.addAttribute("period", selectedPeriod.parameterValue());
        model.addAttribute("periods", AdminComparisonPeriod.values());
        model.addAttribute("from", from == null ? "" : from.toString());
        model.addAttribute("to", to == null ? "" : to.toString());
        model.addAttribute("username", authentication.getName());
        return "admin-dashboard";
    }

    @GetMapping(value = "/admin/dashboard/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportStateComparison(
            @RequestParam(defaultValue = "all") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AdminComparisonPeriod selectedPeriod = AdminComparisonPeriod.fromParameter(period);
        AdminStateComparisonReport report = monitoringService.getAdminStateComparison(selectedPeriod, from, to);
        String csv = buildCsv(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, CSV_CONTENT_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"national-state-comparison-" + selectedPeriod.parameterValue() + ".csv\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/admin/sites/{id}")
    public String inspectSite(@PathVariable Long id, Authentication authentication, Model model) {
        SolarSite site = monitoringService.getSiteForAdmin(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("site", site);
        model.addAttribute("readings", monitoringService.getReadingsForAdmin(id));
        model.addAttribute("alerts", monitoringService.getAlertsForAdmin(id));
        model.addAttribute("username", authentication.getName());
        return "admin-site";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalidStateFilter(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(exception.getMessage());
    }

    private String buildCsv(AdminStateComparisonReport report) {
        StringBuilder csv = new StringBuilder(
                "State,Owners,Sites,Capacity_kWp,Actual_Energy_kWh,Ideal_Baseline_kWh,"
                        + "Soiling_Loss_kWh,Weighted_Avg_PR_Percent,Active_Alerts\r\n");
        for (StateComparisonRow row : report.states()) {
            csv.append(csvValue(row.state())).append(',')
                    .append(row.ownersCount()).append(',')
                    .append(row.sitesCount()).append(',')
                    .append(csvNumber(row.totalCapacityKw())).append(',')
                    .append(csvNumber(row.actualEnergyKwh())).append(',')
                    .append(csvNumber(row.idealCleanBaselineKwh())).append(',')
                    .append(csvNumber(row.soilingLossKwh())).append(',')
                    .append(csvNumber(row.weightedAvgPr())).append(',')
                    .append(row.activeAlertsCount()).append("\r\n");
        }
        return csv.toString();
    }

    private String csvValue(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private String csvNumber(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
