package com.solargrid.solargrid_iq.repository;

import com.solargrid.solargrid_iq.model.SystemSyncState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SystemSyncStateRepository extends JpaRepository<SystemSyncState, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select state from SystemSyncState state where state.id = :id")
    java.util.Optional<SystemSyncState> findByIdForUpdate(@Param("id") Long id);
}
