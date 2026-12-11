package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.DailyReading;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DailyReadingRepository extends JpaRepository<DailyReading, Long> {
    List<DailyReading> findAllByOrderByReadingDateAsc();

    List<DailyReading> findAllByOrderByReadingDateDesc();
}
