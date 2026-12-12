package com.solargrid.solargrid_iq.dto;

public record AdminSiteSummary(
        Long siteId,
        String siteName,
        String ownerUsername,
        String state,
        double capacityKw,
        Double latestPerformanceRatio,
        long activeAlertCount) {
}
