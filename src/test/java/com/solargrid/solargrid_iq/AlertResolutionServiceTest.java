package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.repository.AlertLogRepository;
import com.solargrid.solargrid_iq.repository.DailyReadingRepository;
import com.solargrid.solargrid_iq.repository.SolarSiteRepository;
import com.solargrid.solargrid_iq.service.SolarMonitoringService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AlertResolutionServiceTest {

    @Test
    void resolvingAlertStoresTimestampAndIsIdempotent() {
        AlertLogRepository alertRepo = mock(AlertLogRepository.class);
        AlertLog alert = new AlertLog(null, LocalDate.now(), "Low performance");
        when(alertRepo.findById(1L)).thenReturn(Optional.of(alert));
        when(alertRepo.save(any(AlertLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SolarMonitoringService service = new SolarMonitoringService(
                mock(SolarSiteRepository.class),
                mock(DailyReadingRepository.class),
                alertRepo);

        AlertLog resolved = service.resolveAlert(1L).orElseThrow();
        LocalDateTime resolvedAt = resolved.getResolvedAt();

        assertTrue(resolved.isResolved());
        assertNotNull(resolvedAt);
        assertSame(resolved, service.resolveAlert(1L).orElseThrow());
        assertEquals(resolvedAt, resolved.getResolvedAt());
        verify(alertRepo, times(1)).save(alert);
    }

    @Test
    void resolvingUnknownAlertReturnsEmpty() {
        AlertLogRepository alertRepo = mock(AlertLogRepository.class);
        when(alertRepo.findById(404L)).thenReturn(Optional.empty());

        SolarMonitoringService service = new SolarMonitoringService(
                mock(SolarSiteRepository.class),
                mock(DailyReadingRepository.class),
                alertRepo);

        assertTrue(service.resolveAlert(404L).isEmpty());
        verify(alertRepo, never()).save(any(AlertLog.class));
    }
}
