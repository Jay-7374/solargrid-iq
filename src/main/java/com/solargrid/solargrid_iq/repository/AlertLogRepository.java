package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.AlertLog;
import com.solargrid.solargrid_iq.model.MaintenanceServiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface AlertLogRepository extends JpaRepository<AlertLog, Long> {
    List<AlertLog> findByResolvedFalseOrderByReadingDateDesc();

    List<AlertLog> findByResolvedFalseOrderByReadingDateAscIdAsc();

    Optional<AlertLog> findFirstBySolarSite_IdAndResolvedFalseOrderByReadingDateAscIdAsc(Long siteId);

    List<AlertLog> findBySolarSite_IdOrderByReadingDateDesc(Long siteId);

    List<AlertLog> findBySolarSite_IdAndSolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(
            Long siteId, Long ownerId);

    List<AlertLog> findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateDesc(
            Long siteId, Long ownerId);

    List<AlertLog> findAllBySolarSite_Owner_IdOrderByReadingDateDesc(Long ownerId);

    List<AlertLog> findAllBySolarSite_Owner_IdAndResolvedFalseOrderByReadingDateDesc(Long ownerId);

    @Query("""
            select a from AlertLog a
            where a.solarSite.owner.id = :ownerId
              and a.resolved = false
              and (
                (a.recordedAt is not null and a.recordedAt <= :cutoff)
                or
                (a.recordedAt is null and a.readingDate <= :cutoffDate)
              )
            order by a.readingDate desc
            """)
    List<AlertLog> findActiveVisibleByOwner(
            @Param("ownerId") Long ownerId,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("cutoffDate") LocalDate cutoffDate);

    @Query("""
            select a from AlertLog a
            where a.solarSite.id = :siteId
              and a.solarSite.owner.id = :ownerId
              and a.resolved = false
              and (
                (a.recordedAt is not null and a.recordedAt <= :cutoff)
                or
                (a.recordedAt is null and a.readingDate <= :cutoffDate)
              )
            order by a.readingDate desc
            """)
    List<AlertLog> findActiveVisibleBySiteAndOwner(
            @Param("siteId") Long siteId,
            @Param("ownerId") Long ownerId,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("cutoffDate") LocalDate cutoffDate);

    Optional<AlertLog> findByIdAndSolarSite_Owner_Id(Long alertId, Long ownerId);

    long countBySolarSite_IdAndResolvedFalse(Long siteId);

    long countBySolarSite_Owner_IdAndResolvedFalse(Long ownerId);

    List<AlertLog> findByResolvedFalseAndServiceStatusInOrderByRequestedAtAscIdAsc(
            Collection<MaintenanceServiceStatus> serviceStatuses);

    long deleteAllBySolarSite_Owner_Id(Long ownerId);
}
