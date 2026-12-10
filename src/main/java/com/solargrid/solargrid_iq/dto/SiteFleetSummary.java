package com.solargrid.solargrid_iq.dto;

public record SiteFleetSummary(
        Long siteId,
        String siteName,
        double capacityKw,
        Double latestIrradiance,
        Double currentPerformanceRatio,
        String status) {
}
