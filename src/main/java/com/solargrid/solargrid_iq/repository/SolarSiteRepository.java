package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.SolarSite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SolarSiteRepository extends JpaRepository<SolarSite, Long> {
    List<SolarSite> findAllByOwner_IdOrderBySiteNameAsc(Long ownerId);

    List<SolarSite> findAllByStateOrderBySiteNameAsc(String state);

    Optional<SolarSite> findByIdAndOwner_Id(Long id, Long ownerId);

    long countByOwner_Id(Long ownerId);

    long deleteAllByOwner_Id(Long ownerId);
}
