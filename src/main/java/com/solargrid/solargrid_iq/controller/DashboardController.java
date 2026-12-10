package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.dto.SiteAnalysisSnapshot;
import com.solargrid.solargrid_iq.dto.SiteFleetSummary;
import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.repository.*;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
public class DashboardController {
    private final SolarSiteRepository siteRepo;
    private final DailyReadingRepository readingRepo;
    private final AlertLogRepository alertRepo;
    private final SolarMonitoringService monitoringService;

    public DashboardController(SolarSiteRepository siteRepo,
            DailyReadingRepository readingRepo,
            AlertLogRepository alertRepo,
            SolarMonitoringService monitoringService) {
        this.siteRepo = siteRepo;
        this.readingRepo = readingRepo;
        this.alertRepo = alertRepo;
        this.monitoringService = monitoringService;
    }

    @GetMapping("/")
    public String dashboard(Model model, @RequestParam(required = false) Long siteId) {
        List<SolarSite> sites = siteRepo.findAll();
        SolarSite selectedSite = siteId == null
                ? (sites.isEmpty() ? null : sites.get(0))
                : sites.stream()
                        .filter(site -> site.getId().equals(siteId))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Solar site not found"));

        List<DailyReading> chronological = selectedSite == null
                ? List.of()
                : readingRepo.findBySolarSite_IdOrderByReadingDateAscIdAsc(selectedSite.getId());
        List<DailyReading> newestFirst = selectedSite == null
                ? List.of()
                : readingRepo.findBySolarSite_IdOrderByIdDesc(selectedSite.getId());
        List<DailyReading> chartReadings = selectedSite == null
                ? List.of()
                : readingRepo.findTop15BySolarSite_IdOrderByIdDesc(selectedSite.getId()).stream()
                .sorted(Comparator.comparing(DailyReading::getReadingDate).thenComparing(DailyReading::getId))
                .toList();

        double latestPr = newestFirst.isEmpty() ? 0.0 : newestFirst.get(0).getPerformanceRatio();
        double totalEnergy = chronological.stream().mapToDouble(DailyReading::getEnergyKwh).sum();

        model.addAttribute("sites", sites);
        model.addAttribute("selectedSite", selectedSite);
        model.addAttribute("readings", newestFirst);
        model.addAttribute("latestReading", newestFirst.isEmpty() ? null : newestFirst.get(0));
        model.addAttribute("alerts", selectedSite == null
                ? List.of()
                : alertRepo.findBySolarSite_IdAndResolvedFalseOrderByReadingDateDescIdDesc(selectedSite.getId()));
        model.addAttribute("resolvedAlerts", selectedSite == null
                ? List.of()
                : alertRepo.findBySolarSite_IdAndResolvedTrueOrderByIdDesc(selectedSite.getId()));
        model.addAttribute("latestPr", latestPr);
        model.addAttribute("totalEnergy", Math.round(totalEnergy * 10.0) / 10.0);
        model.addAttribute("today", LocalDate.now());

        model.addAttribute("chartDates", chartReadings.stream().map(r -> {
            LocalDateTime timestamp = r.getReadingTimestamp();
            return timestamp != null ? timestamp.toString() : r.getReadingDate().toString();
        }).toList());
        model.addAttribute("chartPrs", chartReadings.stream().map(DailyReading::getPerformanceRatio).toList());

        return "dashboard";
    }

    @PostMapping("/readings/save")
    public String saveReading(@RequestParam Long siteId,
            @RequestParam LocalDate readingDate,
            @RequestParam double energyKwh,
            @RequestParam double irradiance) {
        monitoringService.recordReading(siteId, readingDate, energyKwh, irradiance);
        return "redirect:/?siteId=" + siteId;
    }

    @PostMapping("/sites/save")
    public String saveSite(@RequestParam String siteName,
            @RequestParam double capacityKw,
            @RequestParam String location) {
        monitoringService.addSite(siteName, capacityKw, location);
        return "redirect:/";
    }

    @PostMapping("/alerts/{id}/resolve")
    public String resolveAlert(@PathVariable Long id) {
        monitoringService.resolveAlert(id);
        return "redirect:/";
    }

    @PostMapping("/api/alerts/{id}/resolve")
    @ResponseBody
    public ResponseEntity<Void> resolveAlertApi(@PathVariable Long id) {
        if (monitoringService.resolveAlert(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/telemetry")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> receiveTelemetry(@RequestBody Map<String, Object> payload) {
        Long siteId = Long.valueOf(payload.get("siteId").toString());
        double energyKwh = Double.parseDouble(payload.get("energyKwh").toString());
        double irradiance = Double.parseDouble(payload.get("irradiance").toString());
        Object readingDateValue = payload.get("readingDate");
        LocalDate readingDate = readingDateValue == null
                ? LocalDate.now()
                : LocalDate.parse(readingDateValue.toString());
        String esp32Node = payload.containsKey("esp32Node")
                ? payload.get("esp32Node").toString()
                : "ESP32-" + siteId + "-MANUAL";

        DailyReading reading = monitoringService.recordReading(siteId, readingDate, energyKwh, irradiance);
        Map<String, Object> responseBody = Map.of(
                "message", "Telemetry recorded",
                "siteId", siteId,
                "timestamp", reading.getReadingTimestamp().toString(),
                "esp32Node", esp32Node,
                "energyKwh", reading.getEnergyKwh(),
                "irradiance", reading.getIrradiance(),
                "calculatedPr", reading.getPerformanceRatio(),
                "status", reading.getPerformanceRatio() < 75.0 ? "LOW PR" : "OPTIMAL");
        return ResponseEntity.status(HttpStatus.CREATED).body(responseBody);
    }

    @GetMapping("/api/analysis")
    @ResponseBody
    public ResponseEntity<SiteAnalysisSnapshot> analyzeSite(@RequestParam Long siteId) {
        Optional<SiteAnalysisSnapshot> snapshot = monitoringService.analyzeSite(siteId);
        if (snapshot.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(snapshot.get());
    }

    @GetMapping("/api/fleet")
    @ResponseBody
    public List<SiteFleetSummary> fleetOverview() {
        return monitoringService.getFleetOverview();
    }
}
