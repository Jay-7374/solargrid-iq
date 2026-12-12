package com.solargrid.solargrid_iq.dto;

import java.util.List;

public record AdminDashboardData(
        double nationalCapacityKw,
        double nationalEnergyKwh,
        String selectedState,
        double selectedStateEnergyKwh,
        List<String> states,
        List<StateEnergySummary> energyByState,
        List<AdminSiteSummary> sites) {
}
