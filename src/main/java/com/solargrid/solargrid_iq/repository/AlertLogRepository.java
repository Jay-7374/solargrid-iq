package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.AlertLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AlertLogRepository extends JpaRepository<AlertLog, Long> {
    List<AlertLog> findByResolvedFalseOrderByReadingDateDesc();

    List<AlertLog> findBySolarSite_IdAndResolvedFalseOrderByReadingDateDescIdDesc(Long siteId);

    List<AlertLog> findByResolvedTrueOrderByIdDesc();

    List<AlertLog> findBySolarSite_IdAndResolvedTrueOrderByIdDesc(Long siteId);
}
