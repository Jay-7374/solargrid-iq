package com.solargrid.solargrid_iq.dto;

import com.solargrid.solargrid_iq.model.UserRole;

import java.time.LocalDateTime;

public record AdminUserRow(
        Long id,
        String username,
        UserRole role,
        boolean enabled,
        long registeredSitesCount,
        long activeAlertsCount,
        LocalDateTime createdAt,
        boolean protectedAccount) {
}
