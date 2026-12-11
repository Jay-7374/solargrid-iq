package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.repository.*;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
    public String dashboard(Model model) {
        List<DailyReading> chronological = readingRepo.findAllByOrderByReadingDateAsc();
        List<DailyReading> newestFirst = readingRepo.findAllByOrderByReadingDateDesc();

        double latestPr = newestFirst.isEmpty() ? 0.0 : newestFirst.get(0).getPerformanceRatio();
        double totalEnergy = chronological.stream().mapToDouble(DailyReading::getEnergyKwh).sum();

        model.addAttribute("sites", siteRepo.findAll());
        model.addAttribute("readings", newestFirst);
        model.addAttribute("alerts", alertRepo.findByResolvedFalseOrderByReadingDateDesc());
        model.addAttribute("latestPr", latestPr);
        model.addAttribute("totalEnergy", Math.round(totalEnergy * 10.0) / 10.0);
        model.addAttribute("today", LocalDate.now());

        model.addAttribute("chartDates", chronological.stream().map(r -> r.getReadingDate().toString()).toList());
        model.addAttribute("chartPrs", chronological.stream().map(DailyReading::getPerformanceRatio).toList());

        return "dashboard";
    }

    @PostMapping("/readings/save")
    public String saveReading(@RequestParam Long siteId,
            @RequestParam LocalDate readingDate,
            @RequestParam double energyKwh,
            @RequestParam double irradiance) {
        monitoringService.recordReading(siteId, readingDate, energyKwh, irradiance);
        return "redirect:/";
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

    @PostMapping("/api/telemetry")
    @ResponseBody
    public ResponseEntity<String> receiveTelemetry(@RequestBody Map<String, Object> payload) {
        Long siteId = Long.valueOf(payload.get("siteId").toString());
        double energyKwh = Double.parseDouble(payload.get("energyKwh").toString());
        double irradiance = Double.parseDouble(payload.get("irradiance").toString());

        // Uses your existing service method (adjust method name if yours is logReading
        // / saveReading)
        monitoringService.recordReading(siteId, LocalDate.now(), energyKwh, irradiance);
        return ResponseEntity.ok("Telemetry recorded");
    }
}
