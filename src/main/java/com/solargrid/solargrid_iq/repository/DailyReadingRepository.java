package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.DailyReading;
import com.solargrid.solargrid_iq.dto.StateEnergySummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public interface DailyReadingRepository extends JpaRepository<DailyReading, Long> {
    List<DailyReading> findAllByOrderByReadingDateAscReadingTimeAscIdAsc();

    List<DailyReading> findAllByOrderByReadingDateDescReadingTimeDescIdDesc();

    List<DailyReading> findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateAscReadingTimeAscIdAsc(
            Long siteId, Long ownerId);

    List<DailyReading> findBySolarSite_IdAndSolarSite_Owner_IdOrderByReadingDateDescReadingTimeDescIdDesc(
            Long siteId, Long ownerId);

    List<DailyReading> findBySolarSite_IdOrderByReadingDateAscReadingTimeAscIdAsc(Long siteId);

    List<DailyReading> findBySolarSite_IdOrderByReadingDateDescReadingTimeDescIdDesc(Long siteId);

    List<DailyReading> findAllBySolarSite_Owner_IdOrderByReadingDateDescReadingTimeDescIdDesc(Long ownerId);

    long deleteAllBySolarSite_Owner_Id(Long ownerId);

    @Query("""
            select r from DailyReading r
            where r.solarSite.owner.id = :ownerId
              and (
                (r.recordedAt is not null and r.recordedAt <= :cutoff)
                or
                (r.recordedAt is null and r.readingDate <= :cutoffDate
                    and (r.readingDate < :cutoffDate or r.readingTime is null or r.readingTime <= :cutoffTime))
              )
            order by r.readingDate desc, r.readingTime desc, r.id desc
            """)
    List<DailyReading> findVisibleByOwner(
            @Param("ownerId") Long ownerId,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("cutoffDate") LocalDate cutoffDate,
            @Param("cutoffTime") LocalTime cutoffTime);

    @Query("""
            select r from DailyReading r
            where r.solarSite.id = :siteId
              and r.solarSite.owner.id = :ownerId
              and (
                (r.recordedAt is not null and r.recordedAt <= :cutoff)
                or
                (r.recordedAt is null and r.readingDate <= :cutoffDate
                    and (r.readingDate < :cutoffDate or r.readingTime is null or r.readingTime <= :cutoffTime))
              )
            order by r.readingDate asc, r.readingTime asc, r.id asc
            """)
    List<DailyReading> findVisibleBySiteAndOwnerAscending(
            @Param("siteId") Long siteId,
            @Param("ownerId") Long ownerId,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("cutoffDate") LocalDate cutoffDate,
            @Param("cutoffTime") LocalTime cutoffTime);

    @Query("""
            select r from DailyReading r
            where r.solarSite.id = :siteId
              and r.solarSite.owner.id = :ownerId
              and (
                (r.recordedAt is not null and r.recordedAt <= :cutoff)
                or
                (r.recordedAt is null and r.readingDate <= :cutoffDate
                    and (r.readingDate < :cutoffDate or r.readingTime is null or r.readingTime <= :cutoffTime))
              )
            order by r.readingDate desc, r.readingTime desc, r.id desc
            """)
    List<DailyReading> findVisibleBySiteAndOwnerDescending(
            @Param("siteId") Long siteId,
            @Param("ownerId") Long ownerId,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("cutoffDate") LocalDate cutoffDate,
            @Param("cutoffTime") LocalTime cutoffTime);

    @Query("""
            select r from DailyReading r
            where r.recordedAt > :after and r.recordedAt <= :through
              and r.performanceRatio < 75.0
            order by r.recordedAt asc, r.id asc
            """)
    List<DailyReading> findLowPerformanceReadingsRecordedBetween(
            @Param("after") LocalDateTime after,
            @Param("through") LocalDateTime through);

    @Query("select coalesce(sum(r.energyKwh), 0.0) from DailyReading r")
    Double sumAllEnergyKwh();

    @Query("select coalesce(sum(r.energyKwh), 0.0) from DailyReading r where r.solarSite.state = :state")
    Double sumEnergyKwhByState(@Param("state") String state);

    @Query("""
            select new com.solargrid.solargrid_iq.dto.StateEnergySummary(
                s.state, coalesce(sum(r.energyKwh), 0.0))
            from DailyReading r
            join r.solarSite s
            group by s.state
            order by s.state
            """)
    List<StateEnergySummary> summarizeEnergyByState();
}
