package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.dto.AdminDashboardData;
import com.solargrid.solargrid_iq.model.SolarSite;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class AdminController {
    private final SolarMonitoringService monitoringService;

    public AdminController(SolarMonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping("/admin/dashboard")
    public String dashboard(
            @RequestParam(required = false) String state, Authentication authentication, Model model) {
        AdminDashboardData dashboard = monitoringService.getAdminDashboard(state);
        model.addAttribute("dashboard", dashboard);
        model.addAttribute("username", authentication.getName());
        return "admin-dashboard";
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
}
