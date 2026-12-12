package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.dto.AdminUserRow;
import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AdminUserManagementService {
    private final AppUserRepository userRepository;
    private final SolarSiteRepository siteRepository;
    private final DailyReadingRepository readingRepository;
    private final AlertLogRepository alertRepository;

    public AdminUserManagementService(
            AppUserRepository userRepository,
            SolarSiteRepository siteRepository,
            DailyReadingRepository readingRepository,
            AlertLogRepository alertRepository) {
        this.userRepository = userRepository;
        this.siteRepository = siteRepository;
        this.readingRepository = readingRepository;
        this.alertRepository = alertRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminUserRow> listUsers(String currentAdminUsername) {
        return userRepository.findAllByOrderByUsernameAsc().stream()
                .map(user -> new AdminUserRow(
                        user.getId(),
                        user.getUsername(),
                        user.getRole(),
                        user.isEnabled(),
                        siteRepository.countByOwner_Id(user.getId()),
                        alertRepository.countBySolarSite_Owner_IdAndResolvedFalse(user.getId()),
                        user.getCreatedAt(),
                        isProtected(user, currentAdminUsername)))
                .toList();
    }

    @Transactional
    public boolean toggleEnabled(Long userId, String currentAdminUsername) {
        AppUser user = requireModifiableUser(userId, currentAdminUsername);
        user.setEnabled(!user.isEnabled());
        userRepository.save(user);
        return user.isEnabled();
    }

    @Transactional
    public void deleteUser(Long userId, String currentAdminUsername) {
        AppUser user = requireModifiableUser(userId, currentAdminUsername);
        alertRepository.deleteAllBySolarSite_Owner_Id(userId);
        readingRepository.deleteAllBySolarSite_Owner_Id(userId);
        siteRepository.deleteAllByOwner_Id(userId);
        userRepository.delete(user);
    }

    private AppUser requireModifiableUser(Long userId, String currentAdminUsername) {
        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (isProtected(user, currentAdminUsername)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This administrator account cannot be modified.");
        }
        return user;
    }

    private boolean isProtected(AppUser user, String currentAdminUsername) {
        return user.getRole() == UserRole.ADMIN
                || "admin".equalsIgnoreCase(user.getUsername())
                || user.getUsername().equalsIgnoreCase(currentAdminUsername);
    }
}
