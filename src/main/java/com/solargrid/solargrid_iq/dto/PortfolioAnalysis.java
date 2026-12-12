package com.solargrid.solargrid_iq.dto;

import java.util.List;

public record PortfolioAnalysis(
        AnalysisReport report,
        List<PortfolioSiteSummary> sites,
        int siteCount,
        double totalCapacityKw) {

    public static PortfolioAnalysis empty() {
        return new PortfolioAnalysis(AnalysisReport.empty(), List.of(), 0, 0.0);
    }
}
