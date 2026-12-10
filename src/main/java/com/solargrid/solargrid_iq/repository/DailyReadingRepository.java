package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.DailyReading;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyReadingRepository extends JpaRepository<DailyReading, Long> {
    List<DailyReading> findAllByOrderByReadingDateAsc();

    List<DailyReading> findAllByOrderByReadingDateDesc();

    List<DailyReading> findAllByOrderByIdDesc();

    List<DailyReading> findTop15ByOrderByIdDesc();

    List<DailyReading> findBySolarSite_IdOrderByReadingDateAscIdAsc(Long siteId);

    List<DailyReading> findBySolarSite_IdOrderByIdDesc(Long siteId);

    List<DailyReading> findTop15BySolarSite_IdOrderByIdDesc(Long siteId);

    Optional<DailyReading> findTopBySolarSite_IdOrderByIdDesc(Long siteId);

    List<DailyReading> findBySolarSite_IdAndReadingDateBetweenOrderByReadingDateAscIdAsc(
            Long siteId, LocalDate fromDate, LocalDate toDate);
}
