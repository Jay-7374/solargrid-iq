package com.solargrid.solargrid_iq.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DailyDashboardSnapshotScheduler {
    private final DashboardSnapshotService snapshotService;

    public DailyDashboardSnapshotScheduler(DashboardSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @Scheduled(cron = "0 0 16 * * *", zone = "Asia/Kolkata")
    public void fetchAtFourPmIndiaTime() {
        snapshotService.fetchData();
    }
}
