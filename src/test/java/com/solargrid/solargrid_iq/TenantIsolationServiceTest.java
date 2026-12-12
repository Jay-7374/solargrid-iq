package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantIsolationServiceTest {
    private final SolarSiteRepository siteRepository = mock(SolarSiteRepository.class);
    private final DailyReadingRepository readingRepository = mock(DailyReadingRepository.class);
    private final AlertLogRepository alertRepository = mock(AlertLogRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final SolarMonitoringService service = new SolarMonitoringService(
            siteRepository, readingRepository, alertRepository, userRepository);

    @Test
    void cannotRecordReadingForAnotherUsersSite() {
        when(siteRepository.findByIdAndOwner_Id(42L, 7L)).thenReturn(Optional.empty());

        assertTrue(service.recordReadingForOwner(7L, 42L, LocalDate.now(), 10.0, 5.0).isEmpty());
        verify(readingRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void cannotResolveAnotherUsersAlert() {
        when(alertRepository.findByIdAndSolarSite_Owner_Id(91L, 7L)).thenReturn(Optional.empty());

        assertTrue(service.resolveAlertForOwner(7L, 91L).isEmpty());
        verify(alertRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsNonIndianStateWhenCreatingSite() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.addSiteForOwner(7L, "Test site", 10.0, "Test location", "Not a state"));
        verify(userRepository, never()).findById(7L);
    }
}
